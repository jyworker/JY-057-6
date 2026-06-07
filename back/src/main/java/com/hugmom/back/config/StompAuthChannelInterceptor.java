package com.hugmom.back.config;

import com.hugmom.back.common.JwtUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import java.security.Principal;

@Slf4j
@Configuration
@EnableWebSocketMessageBroker
@Order(Ordered.HIGHEST_PRECEDENCE + 99)
public class StompAuthChannelInterceptor implements WebSocketMessageBrokerConfigurer {

    @Autowired
    private JwtUtil jwtUtil;

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);

                if (StompCommand.CONNECT.equals(accessor.getCommand())) {
                    String token = accessor.getFirstNativeHeader("Authorization");
                    if (token == null) {
                        token = accessor.getFirstNativeHeader("token");
                    }

                    if (token != null && token.startsWith("Bearer ")) {
                        token = token.substring(7);
                    }

                    if (token != null && jwtUtil.validateToken(token)) {
                        final String userId = jwtUtil.getUserIdFromToken(token);
                        if (userId != null) {
                            accessor.setUser(new Principal() {
                                @Override
                                public String getName() {
                                    return userId;
                                }
                            });

                            String deviceId = accessor.getFirstNativeHeader("deviceId");
                            String deviceType = accessor.getFirstNativeHeader("deviceType");
                            if (deviceId != null && accessor.getSessionAttributes() != null) {
                                accessor.getSessionAttributes().put("deviceId", deviceId);
                            }
                            if (deviceType != null && accessor.getSessionAttributes() != null) {
                                accessor.getSessionAttributes().put("deviceType", deviceType);
                            }

                            log.debug("STOMP 认证成功: userId={}", userId);
                        }
                    }
                }

                return MessageBuilder.createMessage(message.getPayload(), accessor.getMessageHeaders());
            }
        });
    }
}
