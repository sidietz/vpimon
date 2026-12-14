package de.oberamsystems.vpimon.calculator;

public class InvalidCalculationRequestException extends RuntimeException {

    public InvalidCalculationRequestException(String message) {
        super(message);
    }
}
