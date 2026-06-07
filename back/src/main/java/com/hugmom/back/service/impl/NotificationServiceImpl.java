package com.hugmom.back.service.impl;

import cn.hutool.core.util.IdUtil;
import com.alibaba.fastjson2.JSON;
import com.hugmom.back.common.NotificationType;
import com.hugmom.back.dto.websocket.WsMessage;
import com.hugmom.back.entity.Notification;
import com.hugmom.back.entity.NotificationSetting;
import com.hugmom.back.entity.UserSession;
import com.hugmom.back.mapper.NotificationMapper;
import com.hugmom.back.service.NotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class NotificationServiceImpl implements NotificationService {

    private static final String REDIS_PREFIX = "hugmom:notification:";
    private static final String SESSION_PREFIX = REDIS_PREFIX + "session:";
    private static final String OFFLINE_MSG_PREFIX = REDIS_PREFIX + "offline:";
    private static final String USER_SESSIONS_PREFIX = REDIS_PREFIX + "user:sessions:";

    @Autowired
    private SimpMessagingTemplate messagingTemplate;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private NotificationMapper notificationMapper;

    @Value("${hugmom.websocket.offline-message-expire:604800}")
    private Long offlineMessageExpire;

    @Value("${hugmom.websocket.max-offline-messages:100}")
    private Integer maxOfflineMessages;

    @Override
    public void sendNotification(String userId, Notification notification) {
        if (!isNotificationTypeEnabled(userId, notification.getType())) {
            log.info("用户 {} 通知类型 {} 已关闭，跳过推送", userId, notification.getType());
            return;
        }

        if (isDoNotDisturbTime(userId)) {
            log.info("用户 {} 当前处于免打扰时段，消息存入离线队列", userId);
            saveOfflineMessage(userId, notification);
            saveNotificationToDB(notification);
            return;
        }

        boolean sent = sendToOnlineSessions(userId, notification);

        if (!sent) {
            log.info("用户 {} 当前无在线会话，消息存入离线队列", userId);
            saveOfflineMessage(userId, notification);
        }

        saveNotificationToDB(notification);
    }

    private boolean sendToOnlineSessions(String userId, Notification notification) {
        Set<Object> sessionIdObjects = redisTemplate.opsForSet()
                .members(USER_SESSIONS_PREFIX + userId);

        if (sessionIdObjects == null || sessionIdObjects.isEmpty()) {
            return false;
        }

        Set<String> sessionIds = new java.util.HashSet<>();
        for (Object obj : sessionIdObjects) {
            if (obj != null) {
                sessionIds.add(obj.toString());
            }
        }

        WsMessage<Notification> message = WsMessage.of(notification.getType(), notification);
        message.setMessageId(notification.getNotificationId());

        boolean sent = false;
        for (String sessionId : sessionIds) {
            try {
                messagingTemplate.convertAndSendToUser(
                        userId,
                        "/queue/notifications",
                        message
                );
                sent = true;
                log.debug("消息已推送到会话: sessionId={}, userId={}", sessionId, userId);
            } catch (Exception e) {
                log.error("推送到会话失败: sessionId={}, error={}", sessionId, e.getMessage());
            }
        }

        return sent;
    }

    private void saveOfflineMessage(String userId, Notification notification) {
        String key = OFFLINE_MSG_PREFIX + userId;
        String notificationJson = JSON.toJSONString(notification);

        redisTemplate.opsForList().leftPush(key, notificationJson);
        redisTemplate.opsForList().trim(key, 0, maxOfflineMessages - 1);
        redisTemplate.expire(key, offlineMessageExpire, TimeUnit.SECONDS);
    }

    private void saveNotificationToDB(Notification notification) {
        try {
            notificationMapper.insertNotification(notification);
        } catch (Exception e) {
            log.error("保存通知到数据库失败: {}", e.getMessage());
        }
    }

    @Override
    public void sendMotherReplyNotification(String userId, Object replyData) {
        Notification notification = new Notification();
        notification.setNotificationId("notif_" + IdUtil.simpleUUID());
        notification.setUserId(userId);
        notification.setType(NotificationType.MOTHER_REPLY);
        notification.setTitle("妈妈的新回复");
        notification.setContent("妈妈给你发来一条温暖的消息");
        notification.setExtraData(JSON.toJSONString(replyData));
        notification.setRelatedType("mother_reply");

        sendNotification(userId, notification);
    }

    @Override
    public void sendAchievementNotification(String userId, Object achievementData) {
        Notification notification = new Notification();
        notification.setNotificationId("notif_" + IdUtil.simpleUUID());
        notification.setUserId(userId);
        notification.setType(NotificationType.ACHIEVEMENT_UNLOCKED);
        notification.setTitle("成就解锁");
        notification.setContent("恭喜你解锁了新成就！");
        notification.setExtraData(JSON.toJSONString(achievementData));
        notification.setRelatedType("achievement");

        sendNotification(userId, notification);
    }

    @Override
    public void sendWelfareContributionNotification(String userId, Object contributionData) {
        Notification notification = new Notification();
        notification.setNotificationId("notif_" + IdUtil.simpleUUID());
        notification.setUserId(userId);
        notification.setType(NotificationType.WELFARE_CONTRIBUTION);
        notification.setTitle("公益贡献更新");
        notification.setContent("你的公益贡献值有新的变化");
        notification.setExtraData(JSON.toJSONString(contributionData));
        notification.setRelatedType("welfare");

        sendNotification(userId, notification);
    }

    @Override
    public void onUserConnected(String sessionId, String userId, String deviceId, String deviceType, String ip) {
        UserSession session = new UserSession();
        session.setSessionId(sessionId);
        session.setUserId(userId);
        session.setDeviceId(deviceId);
        session.setDeviceType(deviceType);
        session.setIp(ip);
        session.setConnectTime(LocalDateTime.now());
        session.setLastHeartbeat(LocalDateTime.now());
        session.setIsOnline(true);

        redisTemplate.opsForValue().set(
                SESSION_PREFIX + sessionId,
                session,
                1,
                TimeUnit.HOURS
        );

        redisTemplate.opsForSet().add(USER_SESSIONS_PREFIX + userId, sessionId);

        log.info("用户连接: userId={}, sessionId={}, deviceId={}", userId, sessionId, deviceId);

        List<Notification> offlineMessages = getOfflineMessages(userId);
        if (!offlineMessages.isEmpty()) {
            for (Notification msg : offlineMessages) {
                try {
                    WsMessage<Notification> message = WsMessage.of(NotificationType.OFFLINE_MESSAGE, msg);
                    message.setMessageId(msg.getNotificationId());
                    messagingTemplate.convertAndSendToUser(
                            userId,
                            "/queue/notifications",
                            message
                    );
                } catch (Exception e) {
                    log.error("推送离线消息失败: {}", e.getMessage());
                }
            }
            clearOfflineMessages(userId);
        }
    }

    @Override
    public void onUserDisconnected(String sessionId) {
        UserSession session = (UserSession) redisTemplate.opsForValue().get(SESSION_PREFIX + sessionId);
        if (session != null) {
            String userId = session.getUserId();
            redisTemplate.delete(SESSION_PREFIX + sessionId);
            redisTemplate.opsForSet().remove(USER_SESSIONS_PREFIX + userId, sessionId);
            log.info("用户断开连接: userId={}, sessionId={}", userId, sessionId);
        }
    }

    @Override
    public void handleHeartbeat(String sessionId) {
        UserSession session = (UserSession) redisTemplate.opsForValue().get(SESSION_PREFIX + sessionId);
        if (session != null) {
            session.setLastHeartbeat(LocalDateTime.now());
            redisTemplate.opsForValue().set(
                    SESSION_PREFIX + sessionId,
                    session,
                    1,
                    TimeUnit.HOURS
            );
            log.debug("心跳更新: sessionId={}", sessionId);
        }
    }

    @Override
    public List<UserSession> getUserSessions(String userId) {
        Set<Object> sessionIdObjects = redisTemplate.opsForSet().members(USER_SESSIONS_PREFIX + userId);
        List<UserSession> sessions = new ArrayList<>();

        if (sessionIdObjects != null) {
            for (Object sessionIdObj : sessionIdObjects) {
                if (sessionIdObj != null) {
                    String sessionId = sessionIdObj.toString();
                    UserSession session = (UserSession) redisTemplate.opsForValue().get(SESSION_PREFIX + sessionId);
                    if (session != null) {
                        sessions.add(session);
                    }
                }
            }
        }

        return sessions;
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Notification> getOfflineMessages(String userId) {
        String key = OFFLINE_MSG_PREFIX + userId;
        List<Object> messageJsons = redisTemplate.opsForList().range(key, 0, -1);
        List<Notification> notifications = new ArrayList<>();

        if (messageJsons != null) {
            for (Object json : messageJsons) {
                try {
                    Notification notification = JSON.parseObject(json.toString(), Notification.class);
                    notifications.add(notification);
                } catch (Exception e) {
                    log.error("解析离线消息失败: {}", e.getMessage());
                }
            }
        }

        return notifications;
    }

    @Override
    public void clearOfflineMessages(String userId) {
        redisTemplate.delete(OFFLINE_MSG_PREFIX + userId);
    }

    @Override
    public NotificationSetting getNotificationSetting(String userId) {
        NotificationSetting setting = notificationMapper.selectSettingByUserId(userId);
        if (setting == null) {
            setting = createDefaultSetting(userId);
            notificationMapper.insertSetting(setting);
        }
        return setting;
    }

    private NotificationSetting createDefaultSetting(String userId) {
        NotificationSetting setting = new NotificationSetting();
        setting.setUserId(userId);
        setting.setMotherReplyEnabled(true);
        setting.setAchievementEnabled(true);
        setting.setWelfareEnabled(true);
        setting.setDoNotDisturbEnabled(false);
        setting.setDoNotDisturbStart("22:00");
        setting.setDoNotDisturbEnd("08:00");
        setting.setVibrationEnabled(true);
        setting.setSoundEnabled(true);
        return setting;
    }

    @Override
    public NotificationSetting updateNotificationSetting(NotificationSetting setting) {
        NotificationSetting existing = notificationMapper.selectSettingByUserId(setting.getUserId());
        if (existing == null) {
            notificationMapper.insertSetting(setting);
        } else {
            notificationMapper.updateSetting(setting);
        }
        return getNotificationSetting(setting.getUserId());
    }

    @Override
    public boolean isDoNotDisturbTime(String userId) {
        NotificationSetting setting = getNotificationSetting(userId);
        if (!setting.getDoNotDisturbEnabled()) {
            return false;
        }

        try {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("HH:mm");
            LocalTime now = LocalTime.now();
            LocalTime start = LocalTime.parse(setting.getDoNotDisturbStart(), formatter);
            LocalTime end = LocalTime.parse(setting.getDoNotDisturbEnd(), formatter);

            if (start.isBefore(end)) {
                return !now.isBefore(start) && !now.isAfter(end);
            } else {
                return !now.isBefore(start) || !now.isAfter(end);
            }
        } catch (Exception e) {
            log.error("免打扰时间解析失败: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public boolean isNotificationTypeEnabled(String userId, String notificationType) {
        NotificationSetting setting = getNotificationSetting(userId);

        switch (notificationType) {
            case NotificationType.MOTHER_REPLY:
                return setting.getMotherReplyEnabled();
            case NotificationType.ACHIEVEMENT_UNLOCKED:
                return setting.getAchievementEnabled();
            case NotificationType.WELFARE_CONTRIBUTION:
                return setting.getWelfareEnabled();
            default:
                return true;
        }
    }

    @Override
    public List<Notification> getUserNotifications(String userId, Integer limit, Integer offset) {
        return notificationMapper.selectNotificationsByUserId(
                userId,
                limit != null ? limit : 20,
                offset != null ? offset : 0
        );
    }

    @Override
    public int getUnreadCount(String userId) {
        return notificationMapper.countUnread(userId);
    }

    @Override
    public void markAsRead(String notificationId) {
        notificationMapper.markAsRead(notificationId);
    }

    @Override
    public void markAllAsRead(String userId) {
        notificationMapper.markAllAsRead(userId);
    }
}
