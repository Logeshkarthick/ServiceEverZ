package com.rvz.serviceeverz.service.impl;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rvz.serviceeverz.dto.request.FreezeWindowRequest;
import com.rvz.serviceeverz.dto.response.FreezeWindowResponse;
import com.rvz.serviceeverz.dto.response.UserEmailResponse;
import com.rvz.serviceeverz.entity.FreezeWindow;
import com.rvz.serviceeverz.enums.FreezeReason;
import com.rvz.serviceeverz.exception.ChangeManagementException;
import com.rvz.serviceeverz.feign.UserServiceClient;
import com.rvz.serviceeverz.repository.FreezeWindowRepository;
import com.rvz.serviceeverz.service.EmailComposerService;
import com.rvz.serviceeverz.service.FreezeWindowService;
import com.rvz.serviceeverz.service.UserLookupService;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class FreezeWindowServiceImpl implements FreezeWindowService {

    private final FreezeWindowRepository freezeWindowRepository;
    private final EmailComposerService emailComposerService;
    private final UserServiceClient userServiceClient;
    private final UserLookupService userLookupService;

    public FreezeWindowServiceImpl(FreezeWindowRepository freezeWindowRepository,
                                    EmailComposerService emailComposerService,
                                    UserServiceClient userServiceClient,
                                    UserLookupService userLookupService) {
        this.freezeWindowRepository = freezeWindowRepository;
        this.emailComposerService = emailComposerService;
        this.userServiceClient = userServiceClient;
        this.userLookupService = userLookupService;
    }

    @Override
    @Transactional
    public FreezeWindowResponse createFreezeWindow(FreezeWindowRequest request) {
        // Only the current date/time (or later) is allowed; 1-minute grace for clock/typing delay
        if (request.getFreezeStart().isBefore(LocalDateTime.now().minusMinutes(1))) {
            throw new ChangeManagementException("Freeze start cannot be in the past.");
        }
        if (!request.getFreezeEnd().isAfter(request.getFreezeStart())) {
            throw new ChangeManagementException("Freeze end must be after freeze start.");
        }
        if (request.getReasonCode() == FreezeReason.OTHER
                && (request.getReasonDetail() == null || request.getReasonDetail().isBlank())) {
            throw new ChangeManagementException("Reason detail is required when reason is 'Other (please specify)'.");
        }
        FreezeWindow fw = new FreezeWindow();
        fw.setReasonCode(request.getReasonCode());
        fw.setReasonDetail(request.getReasonDetail());
        // Keep the legacy free-text column populated until it is dropped from the schema.
        fw.setReason(request.getReasonCode() == FreezeReason.OTHER
                ? request.getReasonDetail()
                : request.getReasonCode().getLabel());
        fw.setFreezeStart(request.getFreezeStart());
        fw.setFreezeEnd(request.getFreezeEnd());
        fw.setCreatedByManagerId(request.getCreatedByManagerId());
        fw.setNotificationSent(false);
        FreezeWindow saved = freezeWindowRepository.save(fw);

        // Best-effort broadcast: a mail problem must never fail the creation itself
        List<String> allEmails = userLookupService.allUserEmails();
        emailComposerService.sendFreezeWindowNotification(allEmails, saved);

        saved.setNotificationSent(!allEmails.isEmpty());
        freezeWindowRepository.save(saved);
        return toResponse(saved);
    }

    @Override
    public List<FreezeWindowResponse> getAllFreezeWindows() {
        return freezeWindowRepository.findAll().stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Override
    public List<FreezeWindowResponse> getActiveFreezeWindows() {
        return freezeWindowRepository.findActiveFreezeWindows(LocalDateTime.now())
            .stream().map(this::toResponse).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public void deleteFreezeWindow(Long id) {
        FreezeWindow fw = freezeWindowRepository.findById(id)
            .orElseThrow(() -> new ChangeManagementException("Freeze window not found: " + id));
        freezeWindowRepository.delete(fw);

        // Tell everyone the freeze was cancelled (best-effort, never blocks the delete)
        try {
            emailComposerService.sendFreezeWindowCancelledNotification(userLookupService.allUserEmails(), fw);
        } catch (Exception ignored) {
            // already logged inside the mail layer
        }
    }

    private FreezeWindowResponse toResponse(FreezeWindow fw) {
        FreezeWindowResponse r = new FreezeWindowResponse();
        r.setId(fw.getId());
        r.setReasonCode(fw.getReasonCode());
        r.setReasonLabel(fw.getReasonCode() != null ? fw.getReasonCode().getLabel() : fw.getReason());
        r.setReasonDetail(fw.getReasonDetail());
        r.setFreezeStart(fw.getFreezeStart());
        r.setFreezeEnd(fw.getFreezeEnd());
        r.setCreatedByManagerId(fw.getCreatedByManagerId());
        r.setNotificationSent(fw.getNotificationSent());
        r.setCreatedAt(fw.getCreatedAt());
     
        r.setCreatedByManagerName(userLookupService.resolveName(fw.getCreatedByManagerId()));
     
        return r;
    }
     
}
