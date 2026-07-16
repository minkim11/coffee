package com.example.coffee.orderevent.service;

public class ExternalPlatformDeliveryInProgressException extends RuntimeException {

    public ExternalPlatformDeliveryInProgressException(Long orderId) {
        super("External platform delivery is already processing. orderId=" + orderId);
    }
}
