package com.bank.transaction.service;

import com.bank.transaction.dto.sysadmin.SystemAdminWorkflowDtos.ConfigUpdateRequest;
import com.bank.transaction.dto.sysadmin.SystemAdminWorkflowDtos.GovernanceDecisionRequest;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.ConfigurationChangeRequest;
import com.bank.transaction.model.SystemConfiguration;
import com.bank.transaction.model.User;
import com.bank.transaction.repository.ConfigurationChangeRequestRepository;
import com.bank.transaction.repository.SystemConfigurationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class SystemConfigurationService {

    private final SystemConfigurationRepository configRepository;
    private final ConfigurationChangeRequestRepository changeRequestRepository;
    private final SystemAccessService accessService;

    public SystemConfigurationService(SystemConfigurationRepository configRepository,
                                      ConfigurationChangeRequestRepository changeRequestRepository,
                                      SystemAccessService accessService) {
        this.configRepository = configRepository;
        this.changeRequestRepository = changeRequestRepository;
        this.accessService = accessService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listAllConfigurations(String category) {
        List<SystemConfiguration> configs = (category != null && !category.isBlank() && !"ALL".equalsIgnoreCase(category))
                ? configRepository.findByCategoryOrderByConfigKeyAsc(category.trim().toUpperCase())
                : configRepository.findAllByOrderByCategoryAscConfigKeyAsc();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("configurations", configs);
        out.put("changeRequests", changeRequestRepository.findAllByOrderByCreatedAtDesc());
        return out;
    }

    @Transactional
    public Map<String, Object> updateOrProposeConfig(String actorUsername, String configKey, ConfigUpdateRequest req) {
        User actor = accessService.getUser(actorUsername);
        SystemConfiguration cfg = configRepository.findByConfigKey(configKey)
                .orElseThrow(() -> new InvalidTransactionException("Configuration key not found: " + configKey));
        if (!cfg.isEditable()) {
            throw new InvalidTransactionException("Configuration key '" + configKey + "' is read-only");
        }

        String proposed = req.getProposedValue().trim();
        validateTypedValue(cfg, proposed);

        if (cfg.isSensitive() || cfg.isRequiresApproval()) {
            // Delegated admins or security-sensitive changes require step-up or Maker-Checker approval
            accessService.requireReauthentication(actorUsername, req.getReauthPassword(), req.getChallengeId());

            boolean weakensSecurity = isSecurityWeakening(cfg.getConfigKey(), cfg.getCurrentValue(), proposed);
            if (weakensSecurity || !accessService.isPrimarySystemAdmin(actorUsername)) {
                ConfigurationChangeRequest cr = new ConfigurationChangeRequest();
                cr.setRequestRef("CFG-CHG-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
                cr.setConfigKey(cfg.getConfigKey());
                cr.setCategory(cfg.getCategory());
                cr.setPreviousValue(cfg.getCurrentValue());
                cr.setProposedValue(proposed);
                cr.setReason(req.getReason().trim());
                cr.setStatus("PENDING_APPROVAL");
                cr.setRequestedBy(actorUsername);
                changeRequestRepository.save(cr);

                accessService.recordAudit(actor, "CONFIG_CHANGE_PROPOSED", "CONFIGURATION", "CONFIG",
                        configKey, cfg.getCurrentValue(), proposed, "PENDING_APPROVAL", "HIGH", req.getReason());
                return Map.of("status", "PENDING_APPROVAL", "requestRef", cr.getRequestRef(), "configKey", configKey);
            }
        }

        String prev = cfg.getCurrentValue();
        cfg.setPreviousValue(prev);
        cfg.setCurrentValue(proposed);
        cfg.setUpdatedBy(actorUsername);
        configRepository.save(cfg);

        accessService.recordAudit(actor, "CONFIG_UPDATED", "CONFIGURATION", "CONFIG",
                configKey, prev, proposed, "SUCCESS", cfg.isSensitive() ? "HIGH" : "INFO", req.getReason());
        return Map.of("status", "APPLIED", "configKey", configKey, "currentValue", proposed, "previousValue", prev);
    }

    @Transactional
    public ConfigurationChangeRequest decideConfigChange(String actorUsername, String requestRef, GovernanceDecisionRequest req) {
        User actor = accessService.getUser(actorUsername);
        accessService.requirePrivilegedTier(actorUsername, "SYSTEM_SECURITY_CONFIG_UPDATE");
        accessService.requireReauthentication(actorUsername, req.getReauthPassword(), req.getChallengeId());

        ConfigurationChangeRequest cr = changeRequestRepository.findByRequestRef(requestRef)
                .orElseThrow(() -> new InvalidTransactionException("Config change request not found: " + requestRef));
        if (!"PENDING_APPROVAL".equalsIgnoreCase(cr.getStatus())) {
            throw new InvalidTransactionException("Request already decided: " + cr.getStatus());
        }
        if (cr.getRequestedBy().equalsIgnoreCase(actorUsername)) {
            throw new InvalidTransactionException("Maker-Checker violation: requester cannot approve own configuration change");
        }

        String dec = req.getDecision().trim().toUpperCase();
        cr.setStatus("APPROVED".equals(dec) ? "APPROVED" : "REJECTED");
        cr.setReviewedBy(actorUsername);
        cr.setReviewNotes(req.getReviewNotes().trim());
        cr.setReviewedAt(OffsetDateTime.now(ZoneOffset.UTC));
        changeRequestRepository.save(cr);

        if ("APPROVED".equals(cr.getStatus())) {
            SystemConfiguration cfg = configRepository.findByConfigKey(cr.getConfigKey())
                    .orElseThrow(() -> new InvalidTransactionException("Config missing: " + cr.getConfigKey()));
            cfg.setPreviousValue(cfg.getCurrentValue());
            cfg.setCurrentValue(cr.getProposedValue());
            cfg.setUpdatedBy(actorUsername);
            configRepository.save(cfg);
        }

        accessService.recordAudit(actor, "CONFIG_CHANGE_" + cr.getStatus(), "CONFIGURATION", "CONFIG_REQUEST",
                requestRef, cr.getPreviousValue(), cr.getProposedValue(), "SUCCESS", "HIGH", req.getReviewNotes());
        return cr;
    }

    @Transactional
    public Map<String, Object> rollbackConfig(String actorUsername, String configKey, String reason, String reauthPassword, String challengeId) {
        User actor = accessService.getUser(actorUsername);
        SystemConfiguration cfg = configRepository.findByConfigKey(configKey)
                .orElseThrow(() -> new InvalidTransactionException("Config key not found: " + configKey));
        if (cfg.getPreviousValue() == null || cfg.getPreviousValue().equals(cfg.getCurrentValue())) {
            throw new InvalidTransactionException("No distinct previous value available for rollback");
        }
        if (cfg.isSensitive() || cfg.isRequiresApproval()) {
            accessService.requirePrivilegedTier(actorUsername, "CONFIG_ROLLBACK");
            accessService.requireReauthentication(actorUsername, reauthPassword, challengeId);
        }

        String rolledBackFrom = cfg.getCurrentValue();
        cfg.setCurrentValue(cfg.getPreviousValue());
        cfg.setPreviousValue(rolledBackFrom);
        cfg.setUpdatedBy(actorUsername);
        configRepository.save(cfg);

        accessService.recordAudit(actor, "CONFIG_ROLLED_BACK", "CONFIGURATION", "CONFIG",
                configKey, rolledBackFrom, cfg.getCurrentValue(), "SUCCESS", "HIGH", reason);
        return Map.of("configKey", configKey, "restoredValue", cfg.getCurrentValue());
    }

    private void validateTypedValue(SystemConfiguration cfg, String value) {
        if ("BOOLEAN".equalsIgnoreCase(cfg.getValueType())) {
            if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
                throw new InvalidTransactionException("Value for '" + cfg.getConfigKey() + "' must be 'true' or 'false'");
            }
        } else if ("INTEGER".equalsIgnoreCase(cfg.getValueType())) {
            try {
                int v = Integer.parseInt(value);
                if ("security.password_min_length".equals(cfg.getConfigKey()) && v < 8) {
                    throw new InvalidTransactionException("Banking password policy forbids minimum length below 8");
                }
                if (v <= 0) {
                    throw new InvalidTransactionException("Numeric threshold must be positive");
                }
            } catch (NumberFormatException ex) {
                throw new InvalidTransactionException("Value for '" + cfg.getConfigKey() + "' must be a valid integer");
            }
        }
    }

    private boolean isSecurityWeakening(String key, String current, String proposed) {
        if ("mfa.enforce_for_admins".equals(key) && "true".equalsIgnoreCase(current) && "false".equalsIgnoreCase(proposed)) {
            return true;
        }
        if ("security.password_min_length".equals(key)) {
            return Integer.parseInt(proposed) < Integer.parseInt(current);
        }
        if ("security.max_failed_login_attempts".equals(key)) {
            return Integer.parseInt(proposed) > Integer.parseInt(current);
        }
        return false;
    }
}
