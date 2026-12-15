package de.oberamsystems.vpimon.web;

import de.oberamsystems.vpimon.config.AuthProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
@RequiredArgsConstructor
public class GlobalModelAttributes {

    private final AuthProperties authProperties;

    @ModelAttribute("registrationEnabled")
    public boolean registrationEnabled() {
        return authProperties.isRegistrationEnabled();
    }

    @ModelAttribute("minPasswordLength")
    public int minPasswordLength() {
        return authProperties.getMinPasswordLength();
    }
}
