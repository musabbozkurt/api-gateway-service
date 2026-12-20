package com.mb.notificationservice.service;

import com.mb.notificationservice.queue.dto.NotificationEventDto;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

public interface SseNotificationService {

    SseEmitter register(Long userId);

    SseEmitter subscribe(Long userId, String application);

    /**
     * Pushes the notification to matching subscribers. Delivery is asynchronous, so a slow or dead
     * client cannot block the caller; failed emitters are removed.
     */
    void send(NotificationEventDto notification);
}
