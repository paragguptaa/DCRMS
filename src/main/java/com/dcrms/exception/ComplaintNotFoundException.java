package com.dcrms.exception;

/** Thrown when a complaint id/ticket does not exist. Formalizes the existing lookup-failure case. */
public class ComplaintNotFoundException extends RuntimeException {
    public ComplaintNotFoundException(String message) {
        super(message);
    }
}
