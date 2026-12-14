package com.serviceeverz.userservice.passwordpolicy.dto;
 
public class InternalPasswordPolicyDto {
 
    private int passwordExpiryDays;
 
    public InternalPasswordPolicyDto() {
    }
 
    public InternalPasswordPolicyDto(int passwordExpiryDays) {
        this.passwordExpiryDays = passwordExpiryDays;
    }
 
    public int getPasswordExpiryDays() {
        return passwordExpiryDays;
    }
 
    public void setPasswordExpiryDays(int passwordExpiryDays) {
        this.passwordExpiryDays = passwordExpiryDays;
    }
}
 