package com.platform.openapi;

public class InvalidOpenApiException extends IllegalArgumentException {
    public InvalidOpenApiException(String message) {
        super(message);
    }

    public InvalidOpenApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
