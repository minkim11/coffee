package com.example.coffee.global.response;

import com.example.coffee.global.error.ErrorCode;

public record ErrorResponse(boolean success, ErrorDetail error) {

    public static ErrorResponse of(ErrorCode errorCode) {
        ErrorDetail error = new ErrorDetail(errorCode.getCode(), errorCode.getMessage());
        return new ErrorResponse(false, error);
    }
}
