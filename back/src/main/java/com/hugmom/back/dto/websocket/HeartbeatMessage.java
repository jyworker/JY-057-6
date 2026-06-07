package com.hugmom.back.dto.websocket;

import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class HeartbeatMessage implements Serializable {

    private static final long serialVersionUID = 1L;

    private String sessionId;

    private LocalDateTime serverTime;

    private Long serverTimestamp;

    public HeartbeatMessage() {
        this.serverTime = LocalDateTime.now();
        this.serverTimestamp = System.currentTimeMillis();
    }

    public HeartbeatMessage(String sessionId) {
        this.sessionId = sessionId;
        this.serverTime = LocalDateTime.now();
        this.serverTimestamp = System.currentTimeMillis();
    }
}
