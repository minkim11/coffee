package com.example.coffee.orderevent.infrastructure.http;

public class ExternalPlatformNonRetryableException extends RuntimeException {

    public ExternalPlatformNonRetryableException(String message) {
        super(message);
    }
}
