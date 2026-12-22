package com.otqms.service;

import java.io.IOException;

/** Indicates that an exchange package is structurally invalid or inconsistent. */
public class ExchangeValidationException extends IOException {
    public ExchangeValidationException(String message) {
        super(message);
    }
}
