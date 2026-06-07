package com.hugmom.back.service;

import com.hugmom.back.entity.Notification;
import com.hugmom.back.entity.NotificationSetting;
import com.hugmom.back.entity.UserSession;

import java.util.List;

public interface NotificationService {

    void sendNotification(String userId, Notification notification);

    void sendMotherReplyNotification(String userId, Object replyData);

    void sendAchievementNotification(String userId, Object achievementData);

    void sendWelfareContributionNotification(String userId, Object contributionData);

    void onUserConnected(String sessionId, String userId, String deviceId, String deviceType, String ip);

    void onUserDisconnected(String sessionId);

    void handleHeartbeat(String sessionId);

    List<UserSession> getUserSessions(String userId);

    List<Notification> getOfflineMessages(String userId);

    void clearOfflineMessages(String userId);

    NotificationSetting getNotificationSetting(String userId);

    NotificationSetting updateNotificationSetting(NotificationSetting setting);

    boolean isDoNotDisturbTime(String userId);

    boolean isNotificationTypeEnabled(String userId, String notificationType);

    List<Notification> getUserNotifications(String userId, Integer limit, Integer offset);

    int getUnreadCount(String userId);

    void markAsRead(String notificationId);

    void markAllAsRead(String userId);
}
