package de.oberamsystems.vpimon.comparison;

public class SalaryComparisonException extends RuntimeException {

    public SalaryComparisonException(String message) {
        super(message);
    }

    public SalaryComparisonException(String message, Throwable cause) {
        super(message, cause);
    }
}
