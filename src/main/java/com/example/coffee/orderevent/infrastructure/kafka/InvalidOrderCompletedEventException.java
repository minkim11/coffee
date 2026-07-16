package com.example.coffee.orderevent.infrastructure.kafka;

public class InvalidOrderCompletedEventException extends RuntimeException {

    public InvalidOrderCompletedEventException(String message) {
        super(message);
    }

    public InvalidOrderCompletedEventException(String message, Throwable cause) {
        super(message, cause);
    }
}
