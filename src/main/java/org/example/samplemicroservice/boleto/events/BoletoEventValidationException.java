package org.example.samplemicroservice.boleto.events;

class BoletoEventValidationException extends IllegalArgumentException {
    private final String category;

    BoletoEventValidationException(String category, String message) {
        super(message);
        this.category = category;
    }

    String category() {
        return category;
    }
}
