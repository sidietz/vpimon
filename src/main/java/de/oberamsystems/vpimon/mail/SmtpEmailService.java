package de.oberamsystems.vpimon.mail;

import de.oberamsystems.vpimon.config.VpimonMailProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class SmtpEmailService implements EmailService {

    private final JavaMailSender mailSender;
    private final VpimonMailProperties mailProperties;

    @Override
    public void sendVerificationEmail(String toEmail, String verificationUrl) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailProperties.getFrom());
        message.setTo(toEmail);
        message.setSubject("vpimon — Verify your email address");
        message.setText("""
                Welcome to vpimon!

                Please verify your email address by opening the link below:
                %s

                If you did not create this account, you can safely ignore this email.
                """.formatted(verificationUrl));
        mailSender.send(message);
        log.info("Dispatched email verification message to {}", toEmail);
    }

    @Override
    public void sendPasswordResetEmail(String toEmail, String resetUrl) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailProperties.getFrom());
        message.setTo(toEmail);
        message.setSubject("vpimon — Password reset request");
        message.setText("""
                A password reset was requested for your vpimon account.

                Open the link below to choose a new password:
                %s

                This link expires shortly and can only be used once. If you did not request a reset, you can safely ignore this email.
                """.formatted(resetUrl));
        mailSender.send(message);
        log.info("Dispatched password reset message to {}", toEmail);
    }
}
