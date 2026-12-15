package de.oberamsystems.vpimon.comparison;

import de.oberamsystems.vpimon.calculator.InflationCalculatorService;
import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import de.oberamsystems.vpimon.calculator.VpiAvailableRange;
import de.oberamsystems.vpimon.config.TimeZoneConfig;
import de.oberamsystems.vpimon.config.VpiProperties;
import de.oberamsystems.vpimon.user.AppUser;
import de.oberamsystems.vpimon.user.AppUserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SalaryProfileService {

    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_DESCRIPTION_LENGTH = 400;
    private static final int MAX_LABEL_LENGTH = 100;
    private static final BigDecimal MAX_INCREASE_PCT = new BigDecimal("500.00");

    private final SalaryProfileRepository profileRepository;
    private final AppUserRepository appUserRepository;
    private final InflationCalculatorService calculatorService;
    private final VpiProperties vpiProperties;
    private final TimeZoneConfig timeZoneConfig;

    @Transactional(readOnly = true)
    public List<SalaryProfile> listSystemProfiles() {
        return profileRepository.findByScopeOrderByNameAsc(ProfileScope.SYSTEM_WIDE);
    }

    @Transactional(readOnly = true)
    public List<SalaryProfile> listUserProfiles(UUID userId) {
        return profileRepository.findByScopeAndUserIdOrderByNameAscCreatedAtAsc(ProfileScope.USER_DEFINED, userId);
    }

    @Transactional(readOnly = true)
    public SalaryProfile getVisibleProfile(UUID userId, UUID profileId) {
        return profileRepository.findVisibleByIdForUser(profileId, userId)
                .orElseThrow(() -> new SalaryComparisonException("Salary profile not found."));
    }

    @Transactional(readOnly = true)
    public FormulaSalaryProfile getOwnedFormulaProfile(UUID userId, UUID profileId) {
        SalaryProfile profile = profileRepository
                .findByIdAndScopeAndUserId(profileId, ProfileScope.USER_DEFINED, userId)
                .orElseThrow(() -> new SalaryComparisonException("Custom salary profile not found."));
        if (profile instanceof FormulaSalaryProfile formula) {
            return formula;
        }
        throw new SalaryComparisonException("Only custom formula profiles can be edited in this form.");
    }

    @Transactional
    public FormulaSalaryProfile createUserFormulaProfile(
            UUID userId,
            String name,
            String description,
            Integer startYear,
            BigDecimal startingAmount,
            SalaryPeriod salaryPeriod,
            BigDecimal annualIncreasePct,
            AdditionalCompensationType additionalCompensationType,
            BigDecimal additionalCompensationValue,
            String additionalCompensationLabel) {
        String countryCode = vpiProperties.getDefaultCountryCode();
        validateFormulaInputs(
                countryCode,
                name,
                startYear,
                startingAmount,
                salaryPeriod,
                annualIncreasePct,
                additionalCompensationType,
                additionalCompensationValue);

        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new SalaryComparisonException("User account not found."));
        OffsetDateTime now = OffsetDateTime.now(timeZoneConfig.getZoneId());

        FormulaSalaryProfile profile = new FormulaSalaryProfile();
        profile.setScope(ProfileScope.USER_DEFINED);
        profile.setUser(user);
        profile.setCountryCode(countryCode);
        profile.setCode(null);
        profile.setName(name.trim());
        profile.setDescription(normalizeText(description, MAX_DESCRIPTION_LENGTH));
        profile.setStartYear(startYear);
        profile.setStartingAmount(startingAmount.setScale(2, RoundingMode.HALF_UP));
        profile.setSalaryPeriod(salaryPeriod);
        profile.setAnnualIncreasePct(annualIncreasePct.setScale(2, RoundingMode.HALF_UP));
        applyAdditionalCompensation(profile, additionalCompensationType, additionalCompensationValue, additionalCompensationLabel);
        profile.setCreatedAt(now);
        profile.setUpdatedAt(now);
        return (FormulaSalaryProfile) profileRepository.save(profile);
    }

    @Transactional
    public FormulaSalaryProfile updateUserFormulaProfile(
            UUID userId,
            UUID profileId,
            String name,
            String description,
            Integer startYear,
            BigDecimal startingAmount,
            SalaryPeriod salaryPeriod,
            BigDecimal annualIncreasePct,
            AdditionalCompensationType additionalCompensationType,
            BigDecimal additionalCompensationValue,
            String additionalCompensationLabel) {
        FormulaSalaryProfile profile = getOwnedFormulaProfile(userId, profileId);
        validateFormulaInputs(
                profile.getCountryCode(),
                name,
                startYear,
                startingAmount,
                salaryPeriod,
                annualIncreasePct,
                additionalCompensationType,
                additionalCompensationValue);

        profile.setName(name.trim());
        profile.setDescription(normalizeText(description, MAX_DESCRIPTION_LENGTH));
        profile.setStartYear(startYear);
        profile.setStartingAmount(startingAmount.setScale(2, RoundingMode.HALF_UP));
        profile.setSalaryPeriod(salaryPeriod);
        profile.setAnnualIncreasePct(annualIncreasePct.setScale(2, RoundingMode.HALF_UP));
        applyAdditionalCompensation(profile, additionalCompensationType, additionalCompensationValue, additionalCompensationLabel);
        profile.setUpdatedAt(OffsetDateTime.now(timeZoneConfig.getZoneId()));
        return (FormulaSalaryProfile) profileRepository.save(profile);
    }

    @Transactional
    public void deleteUserProfile(UUID userId, UUID profileId) {
        SalaryProfile profile = profileRepository
                .findByIdAndScopeAndUserId(profileId, ProfileScope.USER_DEFINED, userId)
                .orElseThrow(() -> new SalaryComparisonException("Custom salary profile not found."));
        profileRepository.delete(profile);
    }

    private void applyAdditionalCompensation(
            SalaryProfile profile,
            AdditionalCompensationType type,
            BigDecimal value,
            String label) {
        AdditionalCompensationType resolvedType = type != null ? type : AdditionalCompensationType.NONE;
        profile.setAdditionalCompensationType(resolvedType);
        if (resolvedType == AdditionalCompensationType.NONE) {
            profile.setAdditionalCompensationValue(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            profile.setAdditionalCompensationLabel(null);
        } else {
            BigDecimal resolvedValue = value != null ? value : BigDecimal.ZERO;
            profile.setAdditionalCompensationValue(resolvedValue.setScale(2, RoundingMode.HALF_UP));
            profile.setAdditionalCompensationLabel(normalizeText(label, MAX_LABEL_LENGTH));
        }
    }

    private void validateFormulaInputs(
            String countryCode,
            String name,
            Integer startYear,
            BigDecimal startingAmount,
            SalaryPeriod salaryPeriod,
            BigDecimal annualIncreasePct,
            AdditionalCompensationType additionalCompensationType,
            BigDecimal additionalCompensationValue) {
        if (name == null || name.isBlank()) {
            throw new SalaryComparisonException("Profile name is required.");
        }
        if (name.trim().length() > MAX_NAME_LENGTH) {
            throw new SalaryComparisonException("Profile name must be at most " + MAX_NAME_LENGTH + " characters.");
        }
        VpiAvailableRange range = calculatorService.getAvailableRange(countryCode);
        if (startYear == null || startYear < range.earliestYear() || startYear > range.latestYear()) {
            throw new SalaryComparisonException(
                    "Start year must be between " + range.earliestYear() + " and " + range.latestYear() + ".");
        }
        if (startingAmount == null || startingAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new SalaryComparisonException("Starting salary must be greater than zero.");
        }
        if (startingAmount.stripTrailingZeros().scale() > 2) {
            throw new SalaryComparisonException("Starting salary must have at most 2 decimal places.");
        }
        if (salaryPeriod == null) {
            throw new SalaryComparisonException("Salary period is required.");
        }
        if (annualIncreasePct == null || annualIncreasePct.compareTo(BigDecimal.ZERO) < 0) {
            throw new SalaryComparisonException("Yearly increase percentage must be 0 or greater.");
        }
        if (annualIncreasePct.compareTo(MAX_INCREASE_PCT) > 0) {
            throw new SalaryComparisonException("Yearly increase percentage cannot exceed 500%.");
        }
        if (annualIncreasePct.stripTrailingZeros().scale() > 2) {
            throw new SalaryComparisonException("Yearly increase percentage must have at most 2 decimal places.");
        }
        if (additionalCompensationType != null && additionalCompensationType != AdditionalCompensationType.NONE) {
            if (additionalCompensationValue == null || additionalCompensationValue.compareTo(BigDecimal.ZERO) < 0) {
                throw new SalaryComparisonException("Additional compensation value must be 0 or greater.");
            }
            if (additionalCompensationValue.stripTrailingZeros().scale() > 2) {
                throw new SalaryComparisonException("Additional compensation value must have at most 2 decimal places.");
            }
        }
    }

    private String normalizeText(String raw, int maxLength) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.length() > maxLength ? trimmed.substring(0, maxLength) : trimmed;
    }
}
