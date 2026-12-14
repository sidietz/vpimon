package de.oberamsystems.vpimon.vpi;

public class VpiCsvParseException extends RuntimeException {

    public VpiCsvParseException(String message) {
        super(message);
    }

    public VpiCsvParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
