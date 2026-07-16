package com.example.coffee.orderevent.infrastructure.http;

import com.example.coffee.orderevent.dto.ExternalPlatformOrderRequest;

public interface ExternalPlatformClient {

    int send(Long orderId, ExternalPlatformOrderRequest request);
}
