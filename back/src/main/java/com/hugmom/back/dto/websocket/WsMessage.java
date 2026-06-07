package com.hugmom.back.dto.websocket;

import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class WsMessage<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    private String messageId;

    private String type;

    private T payload;

    private LocalDateTime timestamp;

    public WsMessage() {
        this.timestamp = LocalDateTime.now();
    }

    public WsMessage(String type, T payload) {
        this.type = type;
        this.payload = payload;
        this.timestamp = LocalDateTime.now();
    }

    public static <T> WsMessage<T> of(String type, T payload) {
        return new WsMessage<>(type, payload);
    }
}
