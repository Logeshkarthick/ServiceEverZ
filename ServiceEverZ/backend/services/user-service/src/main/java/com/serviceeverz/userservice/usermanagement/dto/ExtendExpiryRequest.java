package com.serviceeverz.userservice.usermanagement.dto;
 
import java.time.LocalDateTime;
import jakarta.validation.constraints.NotNull;
 
public class ExtendExpiryRequest {
    @NotNull
    private LocalDateTime accountExpiryDate;
 
    public LocalDateTime getAccountExpiryDate() { return accountExpiryDate; }
    public void setAccountExpiryDate(LocalDateTime accountExpiryDate) { this.accountExpiryDate = accountExpiryDate; }
}
 