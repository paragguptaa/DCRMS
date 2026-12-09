package com.dcrms.exception;

/** Thrown when staff attempts to mark a complaint RESOLVED without uploading proof. */
public class ResolutionProofRequiredException extends RuntimeException {
    public ResolutionProofRequiredException(String message) {
        super(message);
    }
}
