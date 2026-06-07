package com.hugmom.back.entity;

import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class Notification implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String notificationId;

    private String userId;

    private String type;

    private String title;

    private String content;

    private String relatedId;

    private String relatedType;

    private String extraData;

    private Boolean isRead;

    private LocalDateTime readTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
