package com.mb.notificationservice.service.impl;

import com.mb.notificationservice.enums.NotificationChannel;
import com.mb.notificationservice.queue.dto.NotificationEventDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class SseNotificationServiceImplTest {

    private SseNotificationServiceImpl sseService;

    @BeforeEach
    void setUp() {
        sseService = new SseNotificationServiceImpl(new ObjectMapper());
        sseService.setSender(Runnable::run);
    }

    @SuppressWarnings("unchecked")
    private Map<String, List<SseEmitter>> getEmitters() {
        return (Map<String, List<SseEmitter>>) ReflectionTestUtils.getField(sseService, "emitters");
    }

    @Test
    void register_ShouldReturnEmitterAndStoreIt_WhenUserIdIsProvided() {
        SseEmitter emitter = sseService.register(1L);

        assertNotNull(emitter);
        assertTrue(getEmitters().containsKey("1:default"));
        assertEquals(1, getEmitters().get("1:default").size());
    }

    @Test
    void subscribe_ShouldReturnEmitterAndStoreIt_WhenUserIdAndApplicationAreProvided() {
        SseEmitter emitter = sseService.subscribe(1L, "my-app");

        assertNotNull(emitter);
        assertTrue(getEmitters().containsKey("1:my-app"));
        assertEquals(1, getEmitters().get("1:my-app").size());
    }

    @Test
    void send_ShouldSendToApplicationScopedEmitters_WhenApplicationsAreSet() throws IOException {
        SseEmitter emitter = mock(SseEmitter.class);
        getEmitters().put("1:my-app", new CopyOnWriteArrayList<>(List.of(emitter)));

        NotificationEventDto dto = new NotificationEventDto();
        dto.setUserId(1L);
        dto.setApplications(Set.of("my-app"));
        dto.setChannel(NotificationChannel.PUSH);

        sseService.send(dto);

        verify(emitter).send(any(SseEmitter.SseEventBuilder.class));
    }

    @Test
    void send_ShouldSendToAllUserEmitters_WhenNoApplicationsSpecified() throws IOException {
        SseEmitter emitter1 = mock(SseEmitter.class);
        SseEmitter emitter2 = mock(SseEmitter.class);
        getEmitters().put("1:app-a", new CopyOnWriteArrayList<>(List.of(emitter1)));
        getEmitters().put("1:app-b", new CopyOnWriteArrayList<>(List.of(emitter2)));

        NotificationEventDto dto = new NotificationEventDto();
        dto.setUserId(1L);
        dto.setChannel(NotificationChannel.PUSH);

        sseService.send(dto);

        verify(emitter1).send(any(SseEmitter.SseEventBuilder.class));
        verify(emitter2).send(any(SseEmitter.SseEventBuilder.class));
    }

    @Test
    void send_ShouldSendToApplicationScopedEmitters_WhenUserIdIsNullButApplicationsAreSet() throws IOException {
        SseEmitter emitter1 = mock(SseEmitter.class);
        SseEmitter emitter2 = mock(SseEmitter.class);
        SseEmitter emitter3 = mock(SseEmitter.class);
        getEmitters().put("1:my-app", new CopyOnWriteArrayList<>(List.of(emitter1)));
        getEmitters().put("2:my-app", new CopyOnWriteArrayList<>(List.of(emitter2)));
        getEmitters().put("3:other-app", new CopyOnWriteArrayList<>(List.of(emitter3)));

        NotificationEventDto dto = new NotificationEventDto();
        dto.setUserId(null);
        dto.setApplications(Set.of("my-app"));
        dto.setChannel(NotificationChannel.PUSH);

        sseService.send(dto);

        verify(emitter1).send(any(SseEmitter.SseEventBuilder.class));
        verify(emitter2).send(any(SseEmitter.SseEventBuilder.class));
    }

    @Test
    void send_ShouldBroadcastToAll_WhenUserIdIsNullAndApplicationsAreEmpty() throws IOException {
        SseEmitter emitter1 = mock(SseEmitter.class);
        SseEmitter emitter2 = mock(SseEmitter.class);
        getEmitters().put("1:app-a", new CopyOnWriteArrayList<>(List.of(emitter1)));
        getEmitters().put("2:app-b", new CopyOnWriteArrayList<>(List.of(emitter2)));

        NotificationEventDto dto = new NotificationEventDto();
        dto.setUserId(null);
        dto.setChannel(NotificationChannel.PUSH);

        sseService.send(dto);

        verify(emitter1).send(any(SseEmitter.SseEventBuilder.class));
        verify(emitter2).send(any(SseEmitter.SseEventBuilder.class));
    }

    @Test
    void send_ShouldRemoveOnlyFailedEmitter_WhenSendThrowsIOException() throws IOException {
        SseEmitter brokenEmitter = mock(SseEmitter.class);
        SseEmitter healthyEmitter = mock(SseEmitter.class);
        doThrow(new IOException("broken pipe")).when(brokenEmitter).send(any(SseEmitter.SseEventBuilder.class));
        getEmitters().put("1:my-app", new CopyOnWriteArrayList<>(List.of(brokenEmitter, healthyEmitter)));

        NotificationEventDto dto = new NotificationEventDto();
        dto.setUserId(1L);
        dto.setApplications(Set.of("my-app"));
        dto.setChannel(NotificationChannel.PUSH);

        sseService.send(dto);

        assertTrue(getEmitters().containsKey("1:my-app"));
        assertEquals(1, getEmitters().get("1:my-app").size());
    }

    @Test
    void send_ShouldRemoveKeyEntry_WhenAllEmittersFail() throws IOException {
        SseEmitter emitter = mock(SseEmitter.class);
        doThrow(new IOException("broken pipe")).when(emitter).send(any(SseEmitter.SseEventBuilder.class));
        getEmitters().put("1:my-app", new CopyOnWriteArrayList<>(List.of(emitter)));

        NotificationEventDto dto = new NotificationEventDto();
        dto.setUserId(1L);
        dto.setApplications(Set.of("my-app"));
        dto.setChannel(NotificationChannel.PUSH);

        sseService.send(dto);

        assertFalse(getEmitters().containsKey("1:my-app"));
    }

    @Test
    void send_ShouldNotBlockCaller_WhenDeliveryIsDispatchedToExecutor() throws IOException {
        // Arrange
        List<Runnable> queued = new ArrayList<>();
        sseService.setSender(queued::add);
        SseEmitter emitter = mock(SseEmitter.class);
        getEmitters().put("1:my-app", new CopyOnWriteArrayList<>(List.of(emitter)));

        NotificationEventDto dto = new NotificationEventDto();
        dto.setUserId(1L);
        dto.setApplications(Set.of("my-app"));
        dto.setChannel(NotificationChannel.PUSH);

        // Act
        sseService.send(dto);

        // Assertions
        assertEquals(1, queued.size());
        verify(emitter, never()).send(any(SseEmitter.SseEventBuilder.class));

        queued.getFirst().run();
        verify(emitter).send(any(SseEmitter.SseEventBuilder.class));
    }

    @Test
    void sendHeartbeat_ShouldRemoveDeadEmitterAndKeepHealthyOne_WhenHeartbeatRuns() throws IOException {
        // Arrange
        SseEmitter healthy = mock(SseEmitter.class);
        SseEmitter dead = mock(SseEmitter.class);
        doThrow(new IOException("Operation timed out")).when(dead).send(any(SseEmitter.SseEventBuilder.class));
        getEmitters().put("1:my-app", new CopyOnWriteArrayList<>(List.of(healthy, dead)));

        // Act
        sseService.sendHeartbeat();

        // Assertions
        verify(healthy).send(any(SseEmitter.SseEventBuilder.class));
        assertEquals(List.of(healthy), getEmitters().get("1:my-app"));
    }

    @Test
    void send_ShouldRemoveEmitter_WhenEmitterAlreadyCompleted() throws IOException {
        // Arrange
        SseEmitter emitter = mock(SseEmitter.class);
        doThrow(new IllegalStateException("completed")).when(emitter).send(any(SseEmitter.SseEventBuilder.class));
        getEmitters().put("1:my-app", new CopyOnWriteArrayList<>(List.of(emitter)));

        NotificationEventDto dto = new NotificationEventDto();
        dto.setUserId(1L);
        dto.setApplications(Set.of("my-app"));
        dto.setChannel(NotificationChannel.PUSH);

        // Act
        sseService.send(dto);

        // Assertions
        assertFalse(getEmitters().containsKey("1:my-app"));
    }

    @Test
    void subscribe_ShouldUseFiniteTimeout_WhenEmitterIsCreated() {
        // Arrange
        // Act
        SseEmitter emitter = sseService.subscribe(1L, "my-app");

        // Assertions
        assertEquals(30 * 60 * 1000L, emitter.getTimeout());
    }

    @Test
    void sendHeartbeat_ShouldSkipEmitter_WhenPreviousHeartbeatIsStillInFlight() {
        // Arrange
        List<Runnable> queued = new ArrayList<>();
        sseService.setSender(queued::add);
        SseEmitter emitter = mock(SseEmitter.class);
        getEmitters().put("1:my-app", new CopyOnWriteArrayList<>(List.of(emitter)));

        // Act
        sseService.sendHeartbeat();
        sseService.sendHeartbeat();

        // Assertions
        assertEquals(1, queued.size());

        queued.getFirst().run();
        sseService.sendHeartbeat();
        assertEquals(2, queued.size());
    }

    @Test
    void sendHeartbeat_ShouldAllowNextHeartbeat_WhenPreviousHeartbeatFailed() throws IOException {
        // Arrange
        List<Runnable> queued = new ArrayList<>();
        sseService.setSender(queued::add);
        SseEmitter emitter = mock(SseEmitter.class);
        doThrow(new IOException("Operation timed out")).when(emitter).send(any(SseEmitter.SseEventBuilder.class));
        getEmitters().put("1:my-app", new CopyOnWriteArrayList<>(List.of(emitter)));

        // Act
        sseService.sendHeartbeat();
        queued.getFirst().run();

        // Assertions
        assertFalse(getEmitters().containsKey("1:my-app"));
        sseService.sendHeartbeat();
        assertEquals(1, queued.size());
    }
}
