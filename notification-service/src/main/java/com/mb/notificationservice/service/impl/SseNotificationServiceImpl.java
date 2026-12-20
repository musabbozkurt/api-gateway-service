package com.mb.notificationservice.service.impl;

import com.mb.notificationservice.queue.dto.NotificationEventDto;
import com.mb.notificationservice.service.SseNotificationService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.AccessLevel;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections.CollectionUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class SseNotificationServiceImpl implements SseNotificationService {

    private static final long EMITTER_TIMEOUT_MS = TimeUnit.MINUTES.toMillis(30);
    private static final long HEARTBEAT_SECONDS = 30;

    private final ObjectWriter compactWriter;
    private final Map<String, List<SseEmitter>> emitters = new ConcurrentHashMap<>();

    /**
     * Emitters whose heartbeat write is still running; used to skip them so a blocked dead client holds at most one thread.
     */
    private final Set<SseEmitter> heartbeatsInFlight = ConcurrentHashMap.newKeySet();
    private final ScheduledExecutorService heartbeatScheduler = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("sse-heartbeat").daemon().factory());
    /**
     * Runs SSE writes on virtual threads. A write to a dead client can block until the TCP timeout,
     * so it must never run on the calling (Kafka listener) thread. Settable in-package for tests.
     */
    @Setter(AccessLevel.PACKAGE)
    private Executor sender = Executors.newVirtualThreadPerTaskExecutor();

    public SseNotificationServiceImpl(ObjectMapper objectMapper) {
        this.compactWriter = objectMapper.writer().without(SerializationFeature.INDENT_OUTPUT);
    }

    @PostConstruct
    void startHeartbeat() {
        heartbeatScheduler.scheduleWithFixedDelay(this::sendHeartbeat, HEARTBEAT_SECONDS, HEARTBEAT_SECONDS, TimeUnit.SECONDS);
    }

    @PreDestroy
    void stopHeartbeat() {
        heartbeatScheduler.shutdownNow();
    }

    @Override
    public SseEmitter register(Long userId) {
        return subscribe(userId, "default");
    }

    @Override
    public SseEmitter subscribe(Long userId, String application) {
        String key = buildKey(userId, application);
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);

        List<SseEmitter> emitterList = emitters.computeIfAbsent(key, _ -> new CopyOnWriteArrayList<>());
        emitterList.add(emitter);

        emitter.onCompletion(() -> removeEmitter(key, emitter));
        emitter.onTimeout(() -> removeEmitter(key, emitter));
        emitter.onError(_ -> removeEmitter(key, emitter));

        sendConnectedEvent(key, emitter);

        return emitter;
    }

    @Override
    public void send(NotificationEventDto notification) {
        String payload = compactWriter.writeValueAsString(notification);
        Set<String> applications = notification.getApplications();
        if (Objects.nonNull(notification.getUserId()) && CollectionUtils.isNotEmpty(applications)) {
            for (String application : applications) {
                String key = buildKey(notification.getUserId(), application);
                sendToKey(key, payload);
            }
        } else if (CollectionUtils.isNotEmpty(notification.getApplications())) {
            sendToApplications(notification.getApplications(), payload);
        } else if (Objects.nonNull(notification.getUserId())) {
            sendToUser(notification.getUserId(), payload);
        } else {
            broadcast(payload);
        }
    }

    private void sendToKey(String key, String data) {
        List<SseEmitter> emitterList = emitters.get(key);
        if (!CollectionUtils.isEmpty(emitterList)) {
            emitterList.forEach(emitter -> doSend(key, emitter, data));
        }
    }

    private void sendToUser(Long userId, String data) {
        String prefix = userId + ":";
        emitters.forEach((key, emitterList) -> {
            if (key.startsWith(prefix)) {
                emitterList.forEach(emitter -> doSend(key, emitter, data));
            }
        });
    }

    private void sendToApplications(Set<String> applications, String data) {
        emitters.forEach((key, emitterList) -> {
            for (String application : applications) {
                String suffix = ":" + application;
                if (key.endsWith(suffix)) {
                    emitterList.forEach(emitter -> doSend(key, emitter, data));
                    break;
                }
            }
        });
    }

    private void broadcast(String data) {
        emitters.forEach((key, emitterList) -> emitterList.forEach(emitter -> doSend(key, emitter, data)));
    }

    /**
     * Pings every emitter so disappeared clients are detected and removed even when no notifications are flowing.
     * An emitter whose previous heartbeat is still blocked in a write is skipped, so a dead client
     * can park at most one heartbeat thread instead of one per tick.
     */
    void sendHeartbeat() {
        emitters.forEach((key, emitterList) -> emitterList.forEach(emitter -> {
            if (heartbeatsInFlight.add(emitter)) {
                deliver(key, emitter, SseEmitter.event().comment("heartbeat"), () -> heartbeatsInFlight.remove(emitter));
            }
        }));
    }

    private void doSend(String key, SseEmitter emitter, String data) {
        deliver(key, emitter, SseEmitter.event().data(data), () -> {
        });
    }

    /**
     * Delivers asynchronously; if the client is gone the emitter is removed. Never blocks the caller.
     */
    private void deliver(String key, SseEmitter emitter, SseEmitter.SseEventBuilder event, Runnable onDone) {
        sender.execute(() -> {
            try {
                emitter.send(event);
            } catch (IOException | IllegalStateException _) {
                log.warn("SSE client gone for key: {}. Removing emitter.", key);
                removeEmitter(key, emitter);
            } finally {
                onDone.run();
            }
        });
    }

    private void sendConnectedEvent(String key, SseEmitter emitter) {
        try {
            emitter.send(SseEmitter.event().name("connected").data("key=" + key));
        } catch (IOException _) {
            log.warn("Failed to send connected event for key: {}", key);
        }
    }

    private void removeEmitter(String key, SseEmitter emitter) {
        List<SseEmitter> emitterList = emitters.get(key);
        if (!CollectionUtils.isEmpty(emitterList)) {
            emitterList.remove(emitter);
            if (emitterList.isEmpty()) {
                emitters.remove(key);
            }
        }
        log.debug("SSE emitter cleaned up for key: {}", key);
    }

    private String buildKey(Long userId, String application) {
        return userId + ":" + application;
    }
}
