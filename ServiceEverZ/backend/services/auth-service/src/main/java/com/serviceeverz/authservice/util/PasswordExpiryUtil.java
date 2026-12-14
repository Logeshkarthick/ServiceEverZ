package com.serviceeverz.authservice.util;
 
import org.springframework.stereotype.Component;
 
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
 
@Component
public class PasswordExpiryUtil {
 
    public boolean isExpired(LocalDateTime passwordChangedAt, Integer passwordExpiryDays) {
        if (passwordExpiryDays == null || passwordExpiryDays <= 0) {
            return false;
        }
        if (passwordChangedAt == null) {
            return true;
        }
        LocalDateTime expiryDate = passwordChangedAt.plusDays(passwordExpiryDays);
        return LocalDateTime.now().isAfter(expiryDate);
    }
 
    /**
     * Whole calendar days remaining until the password expires.
     * - Returns null when expiry is disabled (passwordExpiryDays <= 0).
     * - Returns 0 or negative once the password is already expired.
     * - A null passwordChangedAt is treated as "expired now" (0 days left).
     */
    public Integer daysUntilExpiry(LocalDateTime passwordChangedAt, Integer passwordExpiryDays) {
        if (passwordExpiryDays == null || passwordExpiryDays <= 0) {
            return null;
        }
        if (passwordChangedAt == null) {
            return 0;
        }
        LocalDate expiryDate = passwordChangedAt.toLocalDate().plusDays(passwordExpiryDays);
        long days = ChronoUnit.DAYS.between(LocalDate.now(), expiryDate);
        return (int) days;
    }
 
    /**
     * True only for the "soft warning" window: password is NOT yet expired,
     * but will expire within warningDays days (inclusive of 0 = expires today).
     * Once fully expired this returns false — that's the separate hard-stop
     * case handled by passwordExpired instead.
     */
    public boolean isExpiringSoon(LocalDateTime passwordChangedAt, Integer passwordExpiryDays, int warningDays) {
        if (isExpired(passwordChangedAt, passwordExpiryDays)) {
            return false;
        }
        Integer daysLeft = daysUntilExpiry(passwordChangedAt, passwordExpiryDays);
        if (daysLeft == null) {
            return false;
        }
        return daysLeft >= 0 && daysLeft <= warningDays;
    }
}
 