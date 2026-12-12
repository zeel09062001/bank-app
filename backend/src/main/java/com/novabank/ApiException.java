package com.novabank;

import org.springframework.http.HttpStatus;

/** An error with an HTTP status, returned to the client as {"error": "..."}. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message);
    }

    public static ApiException notFound(String message) {
        return new ApiException(HttpStatus.NOT_FOUND, message);
    }

    public static ApiException insufficientFunds() {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "Insufficient funds");
    }
}
