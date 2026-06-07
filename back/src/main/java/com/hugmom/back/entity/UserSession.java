package com.hugmom.back.entity;

import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class UserSession implements Serializable {

    private static final long serialVersionUID = 1L;

    private String sessionId;

    private String userId;

    private String deviceId;

    private String deviceType;

    private String ip;

    private LocalDateTime connectTime;

    private LocalDateTime lastHeartbeat;

    private Boolean isOnline;
}
