package de.oberamsystems.vpimon.calculator;

import lombok.Getter;

@Getter
public class VpiDataUnavailableException extends RuntimeException {

    private final String countryCode;
    private final Integer earliestYear;
    private final Integer latestYear;
    private final Short latestPublishedMonth;

    public VpiDataUnavailableException(String message, String countryCode) {
        super(message);
        this.countryCode = countryCode;
        this.earliestYear = null;
        this.latestYear = null;
        this.latestPublishedMonth = null;
    }

    public VpiDataUnavailableException(String message, VpiAvailableRange range) {
        super(message);
        this.countryCode = range.countryCode();
        this.earliestYear = range.earliestYear();
        this.latestYear = range.latestYear();
        this.latestPublishedMonth = range.latestMonth();
    }
}
