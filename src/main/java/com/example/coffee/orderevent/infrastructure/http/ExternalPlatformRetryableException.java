package com.example.coffee.orderevent.infrastructure.http;

public class ExternalPlatformRetryableException extends RuntimeException {

    public ExternalPlatformRetryableException(String message) {
        super(message);
    }

    public ExternalPlatformRetryableException(String message, Throwable cause) {
        super(message, cause);
    }
}
