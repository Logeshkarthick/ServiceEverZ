// FILE: auth-service/src/main/java/com/serviceeverz/authservice/service/AuthServiceImpl.java
package com.serviceeverz.authservice.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.serviceeverz.authservice.client.EmailClient;
import com.serviceeverz.authservice.client.RmoServiceClient;
import com.serviceeverz.authservice.client.RoleServiceClient;
import com.serviceeverz.authservice.client.UserServiceClient;
import com.serviceeverz.authservice.dto.LoginRequest;
import com.serviceeverz.authservice.dto.LoginResponse;
import com.serviceeverz.authservice.dto.OtpRequest;
import com.serviceeverz.authservice.dto.PasswordPolicyInternalDto;
import com.serviceeverz.authservice.dto.UserDetailDto;
import com.serviceeverz.authservice.entity.OtpVerification;
import com.serviceeverz.authservice.entity.SupportLogin;
import com.serviceeverz.authservice.repository.OtpRepository;
import com.serviceeverz.authservice.repository.SupportLoginRepository;
import com.serviceeverz.authservice.util.JwtUtil;
import com.serviceeverz.authservice.util.PasswordExpiryUtil;

@Service
public class AuthServiceImpl {

    private final UserServiceClient userServiceClient;
    private final RoleServiceClient roleServiceClient;
    private final RmoServiceClient rmoServiceClient;
    private final JwtUtil jwtUtil;
    private final PasswordEncoder passwordEncoder;
    private final OtpRepository otpRepository;
    private final EmailClient emailClient;
    private final PasswordExpiryUtil passwordExpiryUtil;
    private final SupportLoginRepository supportLoginRepo;

    @Value("${app.password.expiry-warning-days:7}")
    private int passwordExpiryWarningDays;

    private static final int FALLBACK_PASSWORD_EXPIRY_DAYS = 90;

    @Autowired
    public AuthServiceImpl(UserServiceClient userServiceClient,
            RoleServiceClient roleServiceClient,
            RmoServiceClient rmoServiceClient,
            JwtUtil jwtUtil,
            PasswordEncoder passwordEncoder,
            OtpRepository otpRepository,
            EmailClient emailClient,
            PasswordExpiryUtil passwordExpiryUtil, SupportLoginRepository supportLoginRepo) {
        this.userServiceClient = userServiceClient;
        this.roleServiceClient = roleServiceClient;
        this.rmoServiceClient = rmoServiceClient;
        this.jwtUtil = jwtUtil;
        this.passwordEncoder = passwordEncoder;
        this.otpRepository = otpRepository;
        this.emailClient = emailClient;
        this.passwordExpiryUtil = passwordExpiryUtil;
        this.supportLoginRepo = supportLoginRepo;
    }

    private List<String> fetchEffectiveRoles(Long userId, List<String> assignedRoles) {
        if (assignedRoles.contains("ADMIN") || assignedRoles.contains("RMO")) {
            return new ArrayList<>(assignedRoles);
        }

        List<String> effective = new ArrayList<>(assignedRoles);
        try {
            List<String> projectRoles = rmoServiceClient.getEffectiveRolesForUser(userId);
            if (projectRoles != null) {
                for (String r : projectRoles) {
                    if (!effective.contains(r))
                        effective.add(r);
                }
            }
        } catch (Exception e) {
            System.err.println("[AuthService] Could not fetch effective roles: " + e.getMessage());
        }
        return effective;
    }

    private int resolvePasswordExpiryDays() {
        try {
            PasswordPolicyInternalDto policy = userServiceClient.getPasswordPolicy();
            if (policy != null && policy.getPasswordExpiryDays() > 0) {
                return policy.getPasswordExpiryDays();
            }
            return FALLBACK_PASSWORD_EXPIRY_DAYS;
        } catch (Exception e) {
            System.err.println("[AuthService] Could not fetch password policy, using fallback: " + e.getMessage());
            return FALLBACK_PASSWORD_EXPIRY_DAYS;
        }
    }

    private void applyPasswordExpiryFields(LoginResponse response, LocalDateTime passwordChangedAt, boolean isAdmin) {
        int expiryDays = resolvePasswordExpiryDays();

        boolean expired = passwordExpiryUtil.isExpired(passwordChangedAt, expiryDays);
        response.setPasswordExpired(expired);

        if (isAdmin) {
            response.setPasswordExpiringSoon(false);
            response.setDaysUntilPasswordExpiry(null);
            return;
        }

        boolean expiringSoon = passwordExpiryUtil.isExpiringSoon(passwordChangedAt, expiryDays,
                passwordExpiryWarningDays);
        response.setPasswordExpiringSoon(expiringSoon);
        response.setDaysUntilPasswordExpiry(passwordExpiryUtil.daysUntilExpiry(passwordChangedAt, expiryDays));
    }

    public LoginResponse login(LoginRequest req) {
        UserDetailDto user;
        try {
            user = userServiceClient.getUserByEmail(req.getEmail());
        } catch (Exception e) {
            throw new RuntimeException("Invalid email or password");
        }

        if (user == null)
            throw new RuntimeException("Invalid email or password");
        if (user.isAccountLocked())
            throw new RuntimeException("Account is locked. Try again later.");

        String status = user.getStatus();
        if (!"ACTIVE".equals(status) && !"PENDINGACTIVATION".equals(status)) {
            throw new RuntimeException("Account is disabled or inactive. Contact your administrator.");
        }

        if (!passwordEncoder.matches(req.getPassword(), user.getPasswordHash())) {
            userServiceClient.incrementFailedAttempt(req.getEmail());
            throw new RuntimeException("Invalid email or password");
        }

        userServiceClient.resetFailedAttempt(req.getEmail());

        if ("PENDINGACTIVATION".equals(status)) {
            try {
                userServiceClient.activateUser(req.getEmail());
            } catch (Exception e) {
                System.err.println("Failed to activate user: " + e.getMessage());
            }
        }

        List<String> roles;
        try {
            roles = roleServiceClient.getRolesForUser(user.getId());
        } catch (Exception e) {
            roles = List.of();
        }

        boolean isAdmin = roles.contains("ADMIN");

        if (isAdmin) {
            long recentOtpCount = otpRepository.countByEmailAndExpiryTimeAfter(
                    user.getEmail(), LocalDateTime.now().minusSeconds(1));
            if (recentOtpCount > 0) {
                throw new RuntimeException("OTP already sent. Please wait 2 min.");
            }

            String otp = String.valueOf((int) (Math.random() * 900000) + 100000);
            otpRepository.save(new OtpVerification(user.getEmail(), otp,
                    LocalDateTime.now().plusMinutes(2), false));
            emailClient.sendOtp(new OtpRequest(user.getEmail(), otp));

            LoginResponse response = new LoginResponse();
            response.setMessage("OTP sent to registered email");
            response.setRequiresOtp(true);
            response.setFirstLogin(user.isFirstLogin());
            applyPasswordExpiryFields(response, user.getPasswordChangedAt(), true);
            return response;

        } else {
            List<String> effectiveRoles = fetchEffectiveRoles(user.getId(), roles);

            String token = jwtUtil.generateToken(user.getId(), user.getEmail(), effectiveRoles);

            LoginResponse response = new LoginResponse();
            response.setToken(token);
            response.setTokenType("Bearer");
            response.setExpiresIn(jwtUtil.getExpiration());
            response.setUserId(user.getId());
            response.setEmail(user.getEmail());
            response.setFullName(user.getFirstName() + " " + user.getLastName());
            response.setRoles(roles);
            response.setEffectiveRoles(effectiveRoles);
            response.setFirstLogin(user.isFirstLogin());
            applyPasswordExpiryFields(response, user.getPasswordChangedAt(), false);
            response.setRequiresOtp(false);
            return response;
        }
    }

    public LoginResponse verifyOtp(OtpRequest req) {
        OtpVerification otpData = otpRepository.findTopByEmailOrderByIdDesc(req.getEmail())
                .orElseThrow(() -> new RuntimeException("OTP not found"));
        if (otpData.isVerified())
            throw new RuntimeException("OTP already used");
        if (otpData.getExpiryTime().isBefore(LocalDateTime.now()))
            throw new RuntimeException("OTP expired");
        if (!otpData.getOtp().equals(req.getOtp()))
            throw new RuntimeException("Invalid OTP");

        otpData.setVerified(true);
        otpRepository.save(otpData);

        UserDetailDto user = userServiceClient.getUserByEmail(req.getEmail());
        if ("PENDINGACTIVATION".equals(user.getStatus())) {
            try {
                userServiceClient.activateUser(req.getEmail());
            } catch (Exception e) {
                System.err.println("Failed to activate admin: " + e.getMessage());
            }
        }

        List<String> roles;
        try {
            roles = roleServiceClient.getRolesForUser(user.getId());
        } catch (Exception e) {
            roles = List.of();
        }

        List<String> effectiveRoles = fetchEffectiveRoles(user.getId(), roles);
        boolean isAdmin = roles.contains("ADMIN");

        String token = jwtUtil.generateToken(user.getId(), user.getEmail(), effectiveRoles);

        LoginResponse response = new LoginResponse();
        response.setToken(token);
        response.setTokenType("Bearer");
        response.setExpiresIn(jwtUtil.getExpiration());
        response.setUserId(user.getId());
        response.setEmail(user.getEmail());
        response.setFullName(user.getFirstName() + " " + user.getLastName());
        response.setRoles(roles);
        response.setEffectiveRoles(effectiveRoles);
        response.setFirstLogin(user.isFirstLogin());
        applyPasswordExpiryFields(response, user.getPasswordChangedAt(), isAdmin);
        response.setRequiresOtp(false);
        return response;
    }

    public void resendOtp(OtpRequest req) {
        UserDetailDto user;
        try {
            user = userServiceClient.getUserByEmail(req.getEmail());
        } catch (Exception e) {
            throw new RuntimeException("User not found");
        }

        List<String> roles;
        try {
            roles = roleServiceClient.getRolesForUser(user.getId());
        } catch (Exception e) {
            roles = List.of();
        }

        if (!roles.contains("ADMIN"))
            throw new RuntimeException("Resend OTP is only valid for admin users");

        String otp = String.valueOf((int) (Math.random() * 900000) + 100000);
        otpRepository.save(new OtpVerification(req.getEmail(), otp, LocalDateTime.now().plusMinutes(5), false));
        emailClient.sendOtp(new OtpRequest(req.getEmail(), otp));
    }

    public String logoutStatus(UserDetailDto dto) {
        try {
            SupportLogin records = new SupportLogin();
            records.setEmail(dto.getEmail());
            records.setStatus("LOGOUT");
            records.setTime(LocalDateTime.now());
            supportLoginRepo.save(records);
        } catch (Exception e) {
            e.printStackTrace();
            return e.getMessage();
        }
        return "Audited..";
    }

    public List<SupportLogin> getLoginData() {
        return supportLoginRepo.findAll();
    }
}
