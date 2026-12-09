package com.dcrms.exception;

/** Thrown when an uploaded file fails type/size/name validation. */
public class InvalidFileException extends RuntimeException {
    public InvalidFileException(String message) {
        super(message);
    }
}
