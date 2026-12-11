package com.senac.estoque.service;

public class PdfProcessingLimitException extends RuntimeException {
    public PdfProcessingLimitException(String message) {
        super(message);
    }
}
