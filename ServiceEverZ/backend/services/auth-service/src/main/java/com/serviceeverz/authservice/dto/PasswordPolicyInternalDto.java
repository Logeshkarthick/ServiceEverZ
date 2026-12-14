// FILE: auth-service/src/main/java/com/serviceeverz/authservice/dto/PasswordPolicyInternalDto.java
package com.serviceeverz.authservice.dto;
 
/**
 * Mirrors user-service's InternalPasswordPolicyDto.
 * Only the fields auth-service actually needs.
 */
public class PasswordPolicyInternalDto {
 
    private int passwordExpiryDays;
 
    public PasswordPolicyInternalDto() {
    }
 
    public int getPasswordExpiryDays() {
        return passwordExpiryDays;
    }
 
    public void setPasswordExpiryDays(int passwordExpiryDays) {
        this.passwordExpiryDays = passwordExpiryDays;
    }
}
 