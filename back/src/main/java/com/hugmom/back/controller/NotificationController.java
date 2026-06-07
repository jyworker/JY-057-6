package com.hugmom.back.controller;

import com.hugmom.back.common.NotificationType;
import com.hugmom.back.common.Result;
import com.hugmom.back.dto.websocket.HeartbeatMessage;
import com.hugmom.back.dto.websocket.WsMessage;
import com.hugmom.back.entity.Notification;
import com.hugmom.back.entity.NotificationSetting;
import com.hugmom.back.service.NotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    @Autowired
    private NotificationService notificationService;

    @MessageMapping("/heartbeat")
    @SendToUser("/queue/heartbeat")
    public WsMessage<HeartbeatMessage> handleHeartbeat(@Payload Map<String, Object> payload, Principal principal) {
        String sessionId = payload != null && payload.get("sessionId") != null
                ? payload.get("sessionId").toString()
                : null;

        if (sessionId != null) {
            notificationService.handleHeartbeat(sessionId);
        }

        return WsMessage.of(NotificationType.HEARTBEAT, new HeartbeatMessage(sessionId));
    }

    @GetMapping("")
    public Result<List<Notification>> getNotifications(
            @RequestParam(defaultValue = "20") Integer limit,
            @RequestParam(defaultValue = "0") Integer offset,
            Principal principal) {
        String userId = principal.getName();
        List<Notification> notifications = notificationService.getUserNotifications(userId, limit, offset);
        return Result.success(notifications);
    }

    @GetMapping("/unread-count")
    public Result<Integer> getUnreadCount(Principal principal) {
        String userId = principal.getName();
        int count = notificationService.getUnreadCount(userId);
        return Result.success(count);
    }

    @PutMapping("/{notificationId}/read")
    public Result<Void> markAsRead(@PathVariable String notificationId) {
        notificationService.markAsRead(notificationId);
        return Result.success();
    }

    @PutMapping("/read-all")
    public Result<Void> markAllAsRead(Principal principal) {
        String userId = principal.getName();
        notificationService.markAllAsRead(userId);
        return Result.success();
    }

    @GetMapping("/settings")
    public Result<NotificationSetting> getSettings(Principal principal) {
        String userId = principal.getName();
        NotificationSetting setting = notificationService.getNotificationSetting(userId);
        return Result.success(setting);
    }

    @PutMapping("/settings")
    public Result<NotificationSetting> updateSettings(
            @RequestBody NotificationSetting setting,
            Principal principal) {
        String userId = principal.getName();
        setting.setUserId(userId);
        NotificationSetting updated = notificationService.updateNotificationSetting(setting);
        return Result.success(updated);
    }
}
