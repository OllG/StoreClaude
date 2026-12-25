package com.store.common;

import org.springframework.http.HttpStatus;

/** 409 with a specific code, e.g. EMAIL_TAKEN, DISCOUNT_OVERLAP, INSUFFICIENT_STOCK. */
public class ConflictException extends ApiException {
    public ConflictException(String code, String message) {
        super(HttpStatus.CONFLICT, code, message);
    }
}
