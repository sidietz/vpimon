package de.oberamsystems.vpimon.mail;

public interface EmailService {

    void sendVerificationEmail(String toEmail, String verificationUrl);

    void sendPasswordResetEmail(String toEmail, String resetUrl);
}
