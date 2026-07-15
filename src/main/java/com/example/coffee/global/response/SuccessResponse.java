package com.example.coffee.global.response;

public record SuccessResponse<T>(boolean success, T data) {

    public static <T> SuccessResponse<T> of(T data) {
        return new SuccessResponse<>(true, data);
    }
}
