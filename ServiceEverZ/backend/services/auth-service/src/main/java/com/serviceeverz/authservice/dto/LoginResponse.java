// FILE: auth-service/src/main/java/com/serviceeverz/authservice/dto/LoginResponse.java
package com.serviceeverz.authservice.dto;
 
import java.util.List;
 
public class LoginResponse {
 
    private String token;
    private String tokenType;
    private long expiresIn;
    private Long userId;
    private String email;
    private String fullName;
    private List<String> roles;
 
    private List<String> effectiveRoles;
 
    private boolean firstLogin;
    private boolean passwordExpired;
 
    // ── NEW: password-expiration-notification user story ─────────────────────
    private boolean passwordExpiringSoon;
    private Integer daysUntilPasswordExpiry;
 
    private String message;
    private boolean requiresOtp;
 
    public LoginResponse() {}
 
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public String getTokenType() { return tokenType; }
    public void setTokenType(String tokenType) { this.tokenType = tokenType; }
    public long getExpiresIn() { return expiresIn; }
    public void setExpiresIn(long expiresIn) { this.expiresIn = expiresIn; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public List<String> getRoles() { return roles; }
    public void setRoles(List<String> roles) { this.roles = roles; }
    public List<String> getEffectiveRoles() { return effectiveRoles; }
    public void setEffectiveRoles(List<String> effectiveRoles) { this.effectiveRoles = effectiveRoles; }
    public boolean isFirstLogin() { return firstLogin; }
    public void setFirstLogin(boolean firstLogin) { this.firstLogin = firstLogin; }
    public boolean isPasswordExpired() { return passwordExpired; }
    public void setPasswordExpired(boolean passwordExpired) { this.passwordExpired = passwordExpired; }
    public boolean isPasswordExpiringSoon() { return passwordExpiringSoon; }
    public void setPasswordExpiringSoon(boolean passwordExpiringSoon) { this.passwordExpiringSoon = passwordExpiringSoon; }
    public Integer getDaysUntilPasswordExpiry() { return daysUntilPasswordExpiry; }
    public void setDaysUntilPasswordExpiry(Integer daysUntilPasswordExpiry) { this.daysUntilPasswordExpiry = daysUntilPasswordExpiry; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public boolean isRequiresOtp() { return requiresOtp; }
    public void setRequiresOtp(boolean requiresOtp) { this.requiresOtp = requiresOtp; }
}
 