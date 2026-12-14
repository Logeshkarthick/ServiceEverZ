package com.serviceeverz.userservice.passwordpolicy.controller;
 
import com.serviceeverz.userservice.passwordpolicy.dto.InternalPasswordPolicyDto;
import com.serviceeverz.userservice.passwordpolicy.entity.PasswordPolicy;
import com.serviceeverz.userservice.passwordpolicy.service.IPasswordPolicyService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
 
@RestController
@RequestMapping("/api/v1/internal/password-policy")
public class InternalPasswordPolicyController {
 
    private final IPasswordPolicyService passwordPolicyService;
 
    public InternalPasswordPolicyController(IPasswordPolicyService passwordPolicyService) {
        this.passwordPolicyService = passwordPolicyService;
    }
 
    @GetMapping
    public ResponseEntity<InternalPasswordPolicyDto> getActivePolicy() {
        PasswordPolicy policy = passwordPolicyService.getActivePolicy();
        return ResponseEntity.ok(new InternalPasswordPolicyDto(policy.getPasswordExpiryDays()));
    }
}
 