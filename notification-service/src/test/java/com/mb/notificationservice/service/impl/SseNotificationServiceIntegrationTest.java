package com.mb.notificationservice.service.impl;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.mb.notificationservice.api.controller.NotificationController;
import com.mb.notificationservice.enums.NotificationChannel;
import com.mb.notificationservice.queue.dto.NotificationEventDto;
import com.mb.notificationservice.service.DeviceTokenService;
import com.mb.notificationservice.service.NotificationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.tomcat.autoconfigure.servlet.TomcatServletWebServerAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the real controller, {@link SseNotificationServiceImpl} and an embedded Tomcat. Clients are raw sockets so that a
 * client vanishing (TCP reset) can be simulated exactly as a dead browser or phone would look to the server.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "spring.cloud.config.enabled=false", classes = SseNotificationServiceIntegrationTest.TestConfig.class)
class SseNotificationServiceIntegrationTest {

    private static final String DISPATCHER_LOGGER = "org.apache.catalina.core.ContainerBase.[Tomcat].[localhost].[/].[dispatcherServlet]";
    private static final String APPLICATION = "my-app";
    private static final long WAIT_MS = 10_000;
    private static final AtomicLong USER_IDS = new AtomicLong(1_000);
    private final List<Socket> openSockets = new ArrayList<>();

    @MockitoBean
    private NotificationService notificationService;

    @MockitoBean
    private DeviceTokenService deviceTokenService;

    @Autowired
    private SseNotificationServiceImpl sseService;

    @LocalServerPort
    private int port;
    private ListAppender<ILoggingEvent> dispatcherLogs;
    private long userId;

    @BeforeEach
    void setUp() {
        userId = USER_IDS.incrementAndGet();
        dispatcherLogs = new ListAppender<>();
        dispatcherLogs.start();
        ((Logger) LoggerFactory.getLogger(DISPATCHER_LOGGER)).addAppender(dispatcherLogs);
    }

    @AfterEach
    void tearDown() {
        ((Logger) LoggerFactory.getLogger(DISPATCHER_LOGGER)).detachAppender(dispatcherLogs);
        openSockets.forEach(socket -> {
            try {
                socket.close();
            } catch (IOException _) {
                // already closed
            }
        });
    }

    @Test
    void send_ShouldDeliverToClient_WhenClientIsSubscribed() throws Exception {
        // Arrange
        Socket client = subscribe();

        // Act
        sseService.send(notification("hello-1"));

        // Assertions
        assertTrue(readUntil(client, "hello-1").contains("hello-1"));
    }

    @Test
    void send_ShouldDeliverToAllConnections_WhenSameUserHasMultipleConnections() throws Exception {
        // Arrange
        Socket first = subscribe();
        Socket second = subscribe();

        // Act
        sseService.send(notification("hello-multi"));

        // Assertions
        assertTrue(readUntil(first, "hello-multi").contains("hello-multi"));
        assertTrue(readUntil(second, "hello-multi").contains("hello-multi"));
        assertEquals(2, emittersOf(userId).size());
    }

    @Test
    void send_ShouldRemoveEmitter_WhenClientDisconnectedAbruptly() throws Exception {
        // Arrange
        Socket client = subscribe();

        // Act
        resetConnection(client);

        // Assertions
        awaitCondition("dead emitter was not removed after notifications", () -> {
            sseService.send(notification("to-dead-client"));
            return emittersOf(userId).isEmpty();
        });
    }

    @Test
    void sendHeartbeat_ShouldRemoveEmitter_WhenClientDisconnectedAndNoNotificationsAreSent() throws Exception {
        // Arrange
        Socket client = subscribe();

        // Act
        resetConnection(client);

        // Assertions
        awaitCondition("dead emitter was not removed by heartbeat", () -> {
            sseService.sendHeartbeat();
            return emittersOf(userId).isEmpty();
        });
    }

    @Test
    void send_ShouldKeepDeliveringToHealthyClient_WhenAnotherClientOfSameUserDies() throws Exception {
        // Arrange
        Socket healthy = subscribe();
        Socket dying = subscribe();

        // Act
        resetConnection(dying);
        awaitCondition("dead emitter was not removed", () -> {
            sseService.sendHeartbeat();
            return emittersOf(userId).size() == 1;
        });
        sseService.send(notification("after-death"));

        // Assertions
        assertTrue(readUntil(healthy, "after-death").contains("after-death"));
    }

    @Test
    void send_ShouldDeliverToNewConnection_WhenClientReconnectsAfterDying() throws Exception {
        // Arrange
        Socket dying = subscribe();
        resetConnection(dying);
        awaitCondition("dead emitter was not removed", () -> {
            sseService.sendHeartbeat();
            return emittersOf(userId).isEmpty();
        });

        // Act
        Socket reconnected = subscribe();
        sseService.send(notification("after-reconnect"));

        // Assertions
        assertTrue(readUntil(reconnected, "after-reconnect").contains("after-reconnect"));
        assertEquals(1, emittersOf(userId).size());
    }

    @Test
    void send_ShouldNotThrowOrAffectOtherUsers_WhenDeadClientIsNotifiedRepeatedly() throws Exception {
        // Arrange
        Socket otherUser = subscribe(userId + 100_000);
        Socket dying = subscribe();
        resetConnection(dying);

        // Act
        for (int i = 0; i < 20; i++) {
            sseService.send(notification("repeat-" + i));
        }
        NotificationEventDto other = notification("only-other");
        other.setUserId(userId + 100_000);
        sseService.send(other);

        // Assertions
        assertTrue(readUntil(otherUser, "only-other").contains("only-other"));
    }

    @Test
    void sendHeartbeat_ShouldKeepHealthyClientConnected_WhenHeartbeatRuns() throws Exception {
        // Arrange
        Socket client = subscribe();

        // Act
        sseService.sendHeartbeat();

        // Assertions
        assertTrue(readUntil(client, ":heartbeat").contains(":heartbeat"));
        assertEquals(1, emittersOf(userId).size());
    }

    @Test
    void send_ShouldLogDispatcherServletErrorAtMostOncePerDeadClient_WhenNotificationsKeepComing() throws Exception {
        // Arrange
        int deadClients = 3;
        for (int i = 0; i < deadClients; i++) {
            resetConnection(subscribe());
        }

        // Act
        awaitCondition("dead emitters were not removed", () -> {
            sseService.send(notification("noise"));
            return emittersOf(userId).isEmpty();
        });
        for (int i = 0; i < 20; i++) {
            sseService.send(notification("after-cleanup"));
        }

        // Assertions
        await().during(Duration.ofMillis(500))
                .atMost(Duration.ofSeconds(5))
                .until(() -> dispatcherErrorCount() <= (long) deadClients);
    }

    private long dispatcherErrorCount() {
        return dispatcherLogs.list.stream()
                .filter(event -> event.getLevel() == Level.ERROR)
                .count();
    }

    private Socket subscribe() throws Exception {
        return subscribe(userId);
    }

    private Socket subscribe(long forUserId) throws Exception {
        Socket socket = new Socket("localhost", port);
        socket.setSoTimeout((int) WAIT_MS);
        openSockets.add(socket);
        String request = "GET /api/v1/notifications/stream/user/" + forUserId + "/application/" + APPLICATION + " HTTP/1.1\r\n" + "Host: localhost\r\nAccept: text/event-stream\r\n\r\n";
        socket.getOutputStream().write(request.getBytes(StandardCharsets.UTF_8));
        socket.getOutputStream().flush();
        readUntil(socket, "event:connected");
        return socket;
    }

    // SO_LINGER 0 closes with a TCP RST, which is what the server sees when a client vanishes
    private void resetConnection(Socket socket) throws IOException {
        socket.setSoLinger(true, 0);
        socket.close();
    }

    private String readUntil(Socket socket, String token) throws IOException {
        StringBuilder received = new StringBuilder();
        InputStream in = socket.getInputStream();
        byte[] buffer = new byte[4096];
        while (!received.toString().contains(token)) {
            int read = in.read(buffer);
            if (read < 0) {
                break;
            }
            received.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
        }
        return received.toString();
    }

    private NotificationEventDto notification(String title) {
        NotificationEventDto dto = new NotificationEventDto();
        dto.setUserId(userId);
        dto.setApplications(Set.of(APPLICATION));
        dto.setChannel(NotificationChannel.PUSH);
        dto.setTitle(title);
        return dto;
    }

    @SuppressWarnings("unchecked")
    private List<SseEmitter> emittersOf(long forUserId) {
        Map<String, List<SseEmitter>> emitters = (Map<String, List<SseEmitter>>) ReflectionTestUtils.getField(sseService, "emitters");
        return Optional.ofNullable(emitters).orElse((Map<String, List<SseEmitter>>) List.of()).getOrDefault(forUserId + ":" + APPLICATION, List.of());
    }

    private void awaitCondition(String failureMessage, BooleanSupplier condition) {
        await().alias(failureMessage)
                .atMost(Duration.ofMillis(WAIT_MS))
                .pollInterval(Duration.ofMillis(100))
                .until(condition::getAsBoolean);
    }

    @Configuration
    @ImportAutoConfiguration({
            TomcatServletWebServerAutoConfiguration.class,
            JacksonAutoConfiguration.class,
            DispatcherServletAutoConfiguration.class,
            WebMvcAutoConfiguration.class,
            HttpMessageConvertersAutoConfiguration.class
    })
    @Import({SseNotificationServiceImpl.class, NotificationController.class})
    static class TestConfig {
    }
}
