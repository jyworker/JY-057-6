package com.hugmom.back.mapper;

import com.hugmom.back.entity.Notification;
import com.hugmom.back.entity.NotificationSetting;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface NotificationMapper {

    int insertNotification(Notification notification);

    List<Notification> selectUnreadNotificationsByUserId(@Param("userId") String userId);

    List<Notification> selectNotificationsByUserId(@Param("userId") String userId, 
                                                     @Param("limit") Integer limit, 
                                                     @Param("offset") Integer offset);

    int markAsRead(@Param("notificationId") String notificationId);

    int markAllAsRead(@Param("userId") String userId);

    int countUnread(@Param("userId") String userId);

    NotificationSetting selectSettingByUserId(@Param("userId") String userId);

    int insertSetting(NotificationSetting setting);

    int updateSetting(NotificationSetting setting);

    int deleteNotification(@Param("notificationId") String notificationId);
}
