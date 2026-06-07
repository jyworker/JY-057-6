package com.hugmom.back.config;

import com.hugmom.back.service.NotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;

import java.security.Principal;
import java.util.Map;

@Slf4j
@Component
public class WebSocketEventListener {

    @Autowired
    private NotificationService notificationService;

    @EventListener
    public void handleWebSocketConnectListener(SessionConnectedEvent event) {
        StompHeaderAccessor headerAccessor = StompHeaderAccessor.wrap(event.getMessage());
        String sessionId = headerAccessor.getSessionId();
        Principal principal = headerAccessor.getUser();

        if (principal != null) {
            String userId = principal.getName();

            Map<String, Object> attributes = headerAccessor.getSessionAttributes();
            String deviceId = null;
            String deviceType = null;
            String ip = null;

            if (attributes != null) {
                deviceId = (String) attributes.get("deviceId");
                deviceType = (String) attributes.get("deviceType");
            }

            notificationService.onUserConnected(sessionId, userId, deviceId, deviceType, ip);
            log.info("WebSocket 连接建立: sessionId={}, userId={}", sessionId, userId);
        }
    }

    @EventListener
    public void handleWebSocketDisconnectListener(SessionDisconnectEvent event) {
        StompHeaderAccessor headerAccessor = StompHeaderAccessor.wrap(event.getMessage());
        String sessionId = headerAccessor.getSessionId();

        notificationService.onUserDisconnected(sessionId);
        log.info("WebSocket 连接断开: sessionId={}", sessionId);
    }

    @EventListener
    public void handleSubscriptionListener(SessionSubscribeEvent event) {
        StompHeaderAccessor headerAccessor = StompHeaderAccessor.wrap(event.getMessage());
        String sessionId = headerAccessor.getSessionId();
        String destination = headerAccessor.getDestination();

        log.debug("用户订阅: sessionId={}, destination={}", sessionId, destination);
    }
}
