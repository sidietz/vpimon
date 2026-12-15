package de.oberamsystems.vpimon.web;

import de.oberamsystems.vpimon.config.AuthProperties;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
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

    @ModelAttribute("currentLang")
    public String currentLang(Locale locale) {
        return locale != null && "en".equalsIgnoreCase(locale.getLanguage()) ? "en" : "de";
    }

    @ModelAttribute("currentRequestPath")
    public String currentRequestPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null || uri.isBlank() || uri.startsWith("/error")) {
            return "/";
        }
        return uri;
    }
}
