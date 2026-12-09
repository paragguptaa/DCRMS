package com.dcrms.exception;

/** Thrown when the ML microservice is unreachable or returns an invalid response. */
public class MlServiceException extends RuntimeException {
    public MlServiceException(String message) {
        super(message);
    }
    public MlServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
