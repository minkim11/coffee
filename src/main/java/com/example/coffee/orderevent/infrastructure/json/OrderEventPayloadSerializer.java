package com.example.coffee.orderevent.infrastructure.json;

import com.example.coffee.orderevent.dto.OrderCompletedEventPayload;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class OrderEventPayloadSerializer {

    private final ObjectMapper objectMapper;

    public String serialize(OrderCompletedEventPayload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Failed to serialize order event payload.", exception);
        }
    }
}
