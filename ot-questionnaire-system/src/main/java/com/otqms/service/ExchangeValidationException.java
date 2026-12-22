package com.otqms.service;

import java.io.IOException;

public class ExchangeValidationException extends IOException {
    public ExchangeValidationException(String message) {
        super(message);
    }
}
