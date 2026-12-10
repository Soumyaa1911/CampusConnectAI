
package com.campusconnect;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class PasswordResetService {

    private final EntityManager em;
    private final JavaMailSender mail;
    private final PasswordEncoder passwords;
    private final SecureRandom random = new SecureRandom();

    @Value("${app.frontend-url:http://localhost:5173}")
    private String frontendUrl;

    @Value("${app.mail-enabled:true}")
    private boolean mailEnabled;

    @Value("${app.mail-from}")
    private String mailFrom;

    public PasswordResetService(
            EntityManager em,
            JavaMailSender mail,
            PasswordEncoder passwords) {
        this.em = em;
        this.mail = mail;
        this.passwords = passwords;
    }

    @Transactional
    public void requestReset(String email) {

        if (!mailEnabled) return;

        if (email == null || email.isBlank()) return;

        Account account = em.createQuery(
                "SELECT a FROM Account a WHERE LOWER(a.email) = LOWER(:email)",
                Account.class)
            .setParameter("email", email.trim())
            .getResultStream()
            .findFirst()
            .orElse(null);

        // Do not reveal whether an email address exists.
        if (account == null) return;

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);

        String token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);

        String tokenHash = hash(token);
        LocalDateTime now = LocalDateTime.now();

        // Invalidate previous reset links.
        em.createQuery(
                "DELETE FROM PasswordResetToken t WHERE t.accountId = :accountId")
            .setParameter("accountId", account.id)
            .executeUpdate();

        PasswordResetToken reset = new PasswordResetToken();
        reset.accountId = account.id;
        reset.tokenHash = tokenHash;
        reset.createdAt = now;
        reset.expiresAt = now.plusMinutes(15);

        em.persist(reset);

        String resetUrl = frontendUrl.replaceAll("/+$", "")
                + "/reset-password?token="
                + URLEncoder.encode(token, StandardCharsets.UTF_8);

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(account.email);
        message.setSubject("CampusConnect - Password Reset");
        message.setText(
                "Hello " + account.fullName + ",\n\n"
                + "We received a request to reset your CampusConnect password.\n\n"
                + "Use the link below to choose a new password:\n"
                + resetUrl + "\n\n"
                + "This link expires in 15 minutes and can only be used once.\n"
                + "If you did not request this, you can ignore this email.\n\n"
                + "CampusConnect Team"
        );

        mail.send(message);
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {

        if (token == null || token.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid or expired reset link.");
        }

        // Match the existing application's password rules.
        if (newPassword == null
                || newPassword.length() < 8
                || newPassword.getBytes(StandardCharsets.UTF_8).length > 72
                || !newPassword.matches(".*[A-Za-z].*")
                || !newPassword.matches(".*[0-9].*")) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password must have 8–72 bytes, including a letter and a number.");
        }

        String tokenHash = hash(token);

        PasswordResetToken reset = em.createQuery(
                "SELECT t FROM PasswordResetToken t WHERE t.tokenHash = :hash",
                PasswordResetToken.class)
            .setParameter("hash", tokenHash)
            .setLockMode(LockModeType.PESSIMISTIC_WRITE)
            .getResultStream()
            .findFirst()
            .orElse(null);

        LocalDateTime now = LocalDateTime.now();

        if (reset == null
                || reset.usedAt != null
                || !reset.expiresAt.isAfter(now)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid or expired reset link.");
        }

        Account account = em.find(
                Account.class,
                reset.accountId,
                LockModeType.PESSIMISTIC_WRITE);

        if (account == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid or expired reset link.");
        }

        // Update password using the existing BCrypt encoder.
        account.password = passwords.encode(newPassword);

        // Mark this reset link as used.
        reset.usedAt = now;

        // Invalidate all other reset links for this account.
        em.createQuery(
                "DELETE FROM PasswordResetToken t "
                + "WHERE t.accountId = :accountId AND t.id <> :tokenId")
            .setParameter("accountId", account.id)
            .setParameter("tokenId", reset.id)
            .executeUpdate();
    }

    public static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));

            return HexFormat.of().formatHex(digest);

        } catch (Exception e) {
            throw new IllegalStateException(
                    "Unable to process reset token", e);
        }
    }
}
