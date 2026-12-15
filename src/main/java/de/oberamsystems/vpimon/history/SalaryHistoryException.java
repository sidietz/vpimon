package de.oberamsystems.vpimon.history;

public class SalaryHistoryException extends RuntimeException {

    public SalaryHistoryException(String message) {
        super(message);
    }

    public SalaryHistoryException(String message, Throwable cause) {
        super(message, cause);
    }
}
