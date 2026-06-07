package com.hugmom.back.entity;

import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class NotificationSetting implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String userId;

    private Boolean motherReplyEnabled;

    private Boolean achievementEnabled;

    private Boolean welfareEnabled;

    private Boolean doNotDisturbEnabled;

    private String doNotDisturbStart;

    private String doNotDisturbEnd;

    private Boolean vibrationEnabled;

    private Boolean soundEnabled;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
