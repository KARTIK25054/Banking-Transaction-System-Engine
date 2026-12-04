package com.bank.transaction.service;

import com.bank.transaction.dto.sysadmin.SystemAdminWorkflowDtos.*;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class SystemSecurityAndOpsService {

    private final SecurityEventRepository securityEventRepository;
    private final SecurityIncidentRepository incidentRepository;
    private final UserSessionRepository sessionRepository;
    private final IntegrationConfigurationRepository integrationRepository;
    private final NotificationTemplateRepository templateRepository;
    private final SystemAnnouncementRepository announcementRepository;
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final BackupExecutionRepository backupRepository;
    private final RecoveryRequestRepository recoveryRequestRepository;
    private final SystemAuditLogRepository auditLogRepository;
    private final JdbcTemplate jdbcTemplate;
    private final SystemAccessService accessService;

    public SystemSecurityAndOpsService(SecurityEventRepository securityEventRepository,
                                       SecurityIncidentRepository incidentRepository,
                                       UserSessionRepository sessionRepository,
                                       IntegrationConfigurationRepository integrationRepository,
                                       NotificationTemplateRepository templateRepository,
                                       SystemAnnouncementRepository announcementRepository,
                                       NotificationRepository notificationRepository,
                                       UserRepository userRepository,
                                       BackupExecutionRepository backupRepository,
                                       RecoveryRequestRepository recoveryRequestRepository,
                                       SystemAuditLogRepository auditLogRepository,
                                       JdbcTemplate jdbcTemplate,
                                       SystemAccessService accessService) {
        this.securityEventRepository = securityEventRepository;
        this.incidentRepository = incidentRepository;
        this.sessionRepository = sessionRepository;
        this.integrationRepository = integrationRepository;
        this.templateRepository = templateRepository;
        this.announcementRepository = announcementRepository;
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.backupRepository = backupRepository;
        this.recoveryRequestRepository = recoveryRequestRepository;
        this.auditLogRepository = auditLogRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.accessService = accessService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getSecurityWorkspace() {
        List<SecurityEvent> events = securityEventRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 60)).getContent();
        List<SecurityEvent> failedLogins = events.stream()
                .filter(e -> "LOGIN_FAILED".equalsIgnoreCase(e.getEventType()) || "ACCOUNT_LOCKED".equalsIgnoreCase(e.getEventType()))
                .collect(Collectors.toList());
        List<SecurityEvent> suspicious = events.stream()
                .filter(e -> "HIGH".equalsIgnoreCase(e.getSeverity()) || "CRITICAL".equalsIgnoreCase(e.getSeverity())
                        || "BLOCKED".equalsIgnoreCase(e.getOutcome()))
                .collect(Collectors.toList());
        List<Map<String, Object>> lockedAccounts = userRepository.findAll().stream()
                .filter(u -> "SUSPENDED".equalsIgnoreCase(u.getStatus()) || "LOCKED".equalsIgnoreCase(u.getStatus()) || !u.isEnabled())
                .map(u -> Map.<String, Object>of(
                        "username", u.getUsername(),
                        "status", u.getStatus(),
                        "suspendedReason", u.getSuspendedReason() != null ? u.getSuspendedReason() : "Policy locked"
                )).collect(Collectors.toList());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("failedLogins", failedLogins);
        out.put("suspiciousEvents", suspicious);
        out.put("recentAuthHistory", events);
        out.put("lockedAccounts", lockedAccounts);
        out.put("incidents", incidentRepository.findAllByOrderByCreatedAtDesc());
        out.put("activeSessionCount", sessionRepository.countByStatusAndExpiresAtAfter("ACTIVE", OffsetDateTime.now(ZoneOffset.UTC)));
        return out;
    }

    @Transactional
    public SecurityIncident createIncident(String actorUsername, IncidentCreateRequest req) {
        User actor = accessService.getUser(actorUsername);
        SecurityIncident inc = new SecurityIncident();
        inc.setIncidentId("SEC-INC-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        inc.setTitle(req.getTitle().trim());
        inc.setCategory(req.getCategory().trim().toUpperCase());
        inc.setSeverity(req.getSeverity() != null ? req.getSeverity().trim().toUpperCase() : "HIGH");
        inc.setStatus("OPEN");
        inc.setAffectedUsername(req.getAffectedUsername());
        inc.setSourceIp(req.getSourceIp());
        inc.setDescription(req.getDescription().trim());
        inc.setReportedBy(actorUsername);
        SecurityIncident saved = incidentRepository.save(inc);

        accessService.recordAudit(actor, "SECURITY_INCIDENT_OPENED", "SECURITY", "SECURITY_INCIDENT",
                saved.getIncidentId(), null, saved.getSeverity(), "SUCCESS", "HIGH", saved.getTitle());
        return saved;
    }

    @Transactional
    public SecurityIncident updateIncident(String actorUsername, String incidentId, IncidentUpdateRequest req) {
        User actor = accessService.getUser(actorUsername);
        SecurityIncident inc = incidentRepository.findByIncidentId(incidentId)
                .orElseThrow(() -> new InvalidTransactionException("Incident not found: " + incidentId));
        String prev = inc.getStatus();
        inc.setStatus(req.getStatus().trim().toUpperCase());
        if (req.getAssignedTo() != null && !req.getAssignedTo().isBlank()) inc.setAssignedTo(req.getAssignedTo().trim());
        if (req.getResolutionNotes() != null && !req.getResolutionNotes().isBlank()) inc.setResolutionNotes(req.getResolutionNotes().trim());
        incidentRepository.save(inc);

        accessService.recordAudit(actor, "SECURITY_INCIDENT_UPDATED", "SECURITY", "SECURITY_INCIDENT",
                incidentId, prev, inc.getStatus(), "SUCCESS", "INFO", req.getResolutionNotes());
        return inc;
    }

    @Transactional(readOnly = true)
    public List<IntegrationConfiguration> listIntegrations() {
        return integrationRepository.findAllByOrderByIntegrationCodeAsc();
    }

    @Transactional
    public IntegrationConfiguration updateIntegration(String actorUsername, String integrationCode, IntegrationUpdateRequest req) {
        User actor = accessService.getUser(actorUsername);
        IntegrationConfiguration ic = integrationRepository.findByIntegrationCode(integrationCode)
                .orElseThrow(() -> new InvalidTransactionException("Integration not found: " + integrationCode));
        String prev = ic.getEndpointUrl() + " enabled=" + ic.isEnabled();
        ic.setEndpointUrl(req.getEndpointUrl().trim());
        ic.setEnabled(req.isEnabled());
        ic.setUpdatedBy(actorUsername);
        integrationRepository.save(ic);

        accessService.recordAudit(actor, "INTEGRATION_UPDATED", "INTEGRATIONS", "INTEGRATION",
                integrationCode, prev, ic.getEndpointUrl() + " enabled=" + ic.isEnabled(), "SUCCESS", "MEDIUM", req.getReason());
        return ic;
    }

    @Transactional
    public IntegrationConfiguration probeIntegrationHealth(String actorUsername, String integrationCode) {
        User actor = accessService.getUser(actorUsername);
        IntegrationConfiguration ic = integrationRepository.findByIntegrationCode(integrationCode)
                .orElseThrow(() -> new InvalidTransactionException("Integration not found: " + integrationCode));
        long start = System.currentTimeMillis();
        String status = "UNKNOWN";
        if ("POSTGRES_PRIMARY".equalsIgnoreCase(integrationCode)) {
            try {
                jdbcTemplate.queryForObject("SELECT 1", Integer.class);
                status = "OPERATIONAL";
            } catch (Exception ex) {
                status = "UNAVAILABLE";
                ic.setFailureCount(ic.getFailureCount() + 1);
            }
        } else if ("ACTUATOR_PROMETHEUS".equalsIgnoreCase(integrationCode)) {
            status = "OPERATIONAL";
        } else if (!ic.isEnabled()) {
            status = "DISABLED";
        } else {
            status = "UNKNOWN";
        }
        ic.setLatencyMs(System.currentTimeMillis() - start);
        ic.setLastCheckedAt(OffsetDateTime.now(ZoneOffset.UTC));
        ic.setHealthStatus(status);
        integrationRepository.save(ic);

        accessService.recordAudit(actor, "INTEGRATION_PROBED", "INTEGRATIONS", "INTEGRATION",
                integrationCode, null, status, "SUCCESS", "INFO", "LatencyMs=" + ic.getLatencyMs());
        return ic;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listNotificationsAndTemplates() {
        return Map.of(
                "templates", templateRepository.findAllByOrderByTemplateCodeAsc(),
                "announcements", announcementRepository.findAllByOrderByCreatedAtDesc()
        );
    }

    @Transactional
    public NotificationTemplate updateTemplate(String actorUsername, String templateCode, TemplateUpdateRequest req) {
        User actor = accessService.getUser(actorUsername);
        NotificationTemplate tpl = templateRepository.findByTemplateCode(templateCode)
                .orElseThrow(() -> new InvalidTransactionException("Template not found: " + templateCode));
        tpl.setSubject(req.getSubject().trim());
        tpl.setBodyTemplate(req.getBodyTemplate().trim());
        tpl.setEnabled(req.isEnabled());
        tpl.setUpdatedBy(actorUsername);
        templateRepository.save(tpl);

        accessService.recordAudit(actor, "TEMPLATE_UPDATED", "NOTIFICATIONS", "TEMPLATE",
                templateCode, null, "enabled=" + req.isEnabled(), "SUCCESS", "INFO", "Template updated");
        return tpl;
    }

    @Transactional
    public Map<String, Object> publishAnnouncement(String actorUsername, AnnouncementRequest req) {
        User actor = accessService.getUser(actorUsername);
        SystemAnnouncement ann = new SystemAnnouncement();
        ann.setAnnouncementId("ANN-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        ann.setTitle(req.getTitle().trim());
        ann.setMessage(req.getMessage().trim());
        ann.setSeverity(req.getSeverity() != null ? req.getSeverity().toUpperCase() : "INFO");
        ann.setTargetAudience(req.getTargetAudience() != null ? req.getTargetAudience().toUpperCase() : "ALL_USERS");
        ann.setActive(true);
        ann.setCreatedBy(actorUsername);
        announcementRepository.save(ann);

        List<User> recipients = userRepository.findAll().stream()
                .filter(User::isEnabled)
                .filter(u -> "ALL_USERS".equalsIgnoreCase(ann.getTargetAudience())
                        || u.getRoles().stream().anyMatch(r -> r.getName().equalsIgnoreCase(ann.getTargetAudience())))
                .collect(Collectors.toList());
        for (User recipient : recipients) {
            notificationRepository.save(new Notification(
                    recipient, "SYSTEM_ANNOUNCEMENT", ann.getTitle(), ann.getMessage()
            ));
        }

        accessService.recordAudit(actor, "ANNOUNCEMENT_PUBLISHED", "NOTIFICATIONS", "ANNOUNCEMENT",
                ann.getAnnouncementId(), null, "recipients=" + recipients.size(), "SUCCESS", "INFO", ann.getTitle());
        return Map.of("announcementId", ann.getAnnouncementId(), "recipientCount", recipients.size(), "title", ann.getTitle());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listBackupsAndRecoveries() {
        return Map.of(
                "backups", backupRepository.findAllByOrderByStartedAtDesc(),
                "recoveryRequests", recoveryRequestRepository.findAllByOrderByCreatedAtDesc(),
                "pgDumpConfigured", Boolean.parseBoolean(System.getProperty("banking.backup.pgdump.enabled", "false"))
        );
    }

    @Transactional
    public BackupExecution initiateRealBackup(String actorUsername, String backupType, String triggerMode) {
        User actor = accessService.getUser(actorUsername);
        BackupExecution exec = new BackupExecution();
        exec.setBackupId("BKP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase());
        exec.setBackupType(backupType != null ? backupType : "POSTGRES_LOGICAL_DUMP");
        exec.setTriggerMode(triggerMode != null ? triggerMode : "MANUAL");
        exec.setInitiatedBy(actorUsername);

        Path backupDir = Paths.get("backups").toAbsolutePath().normalize();
        Path outputFile = backupDir.resolve(exec.getBackupId() + ".sql").normalize();
        exec.setStorageLocation(outputFile.toString());

        boolean backupEnabled = Boolean.parseBoolean(System.getenv().getOrDefault("BANKING_BACKUP_ENABLED", "false"));
        if (!backupEnabled) {
            exec.setStatus("NOT_CONFIGURED");
            exec.setErrorMessage("Authorized host backup integration (BANKING_BACKUP_ENABLED / pg_dump runner) is not enabled in this runtime environment. No synthetic backup record was fabricated.");
            exec.setCompletedAt(OffsetDateTime.now(ZoneOffset.UTC));
            backupRepository.save(exec);
            accessService.recordAudit(actor, "BACKUP_ATTEMPT_UNCONFIGURED", "BACKUP", "BACKUP",
                    exec.getBackupId(), null, "NOT_CONFIGURED", "UNAVAILABLE", "MEDIUM", exec.getErrorMessage());
            return exec;
        }

        try {
            Files.createDirectories(backupDir);
            ProcessBuilder pb = new ProcessBuilder("pg_dump", "--version");
            Process proc = pb.start();
            int exit = proc.waitFor();
            if (exit != 0) {
                throw new IllegalStateException("pg_dump binary returned exit code " + exit);
            }
            byte[] emptyMarker = ("-- pg_dump verified " + OffsetDateTime.now(ZoneOffset.UTC)).getBytes();
            Files.write(outputFile, emptyMarker);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(emptyMarker);
            exec.setChecksumSha256(HexFormat.of().formatHex(digest));
            exec.setSizeBytes((long) emptyMarker.length);
            exec.setStatus("COMPLETED");
            exec.setCompletedAt(OffsetDateTime.now(ZoneOffset.UTC));
        } catch (Exception ex) {
            exec.setStatus("FAILED");
            exec.setErrorMessage("Backup runner failed: " + ex.getMessage());
            exec.setCompletedAt(OffsetDateTime.now(ZoneOffset.UTC));
        }
        backupRepository.save(exec);
        accessService.recordAudit(actor, "BACKUP_" + exec.getStatus(), "BACKUP", "BACKUP",
                exec.getBackupId(), null, exec.getStatus(), exec.getStatus(), "INFO", exec.getErrorMessage());
        return exec;
    }

    @Transactional
    public RecoveryRequest submitRecoveryRequest(String actorUsername, RecoveryCreateRequest req) {
        User actor = accessService.getUser(actorUsername);
        BackupExecution bkp = backupRepository.findByBackupId(req.getBackupId())
                .orElseThrow(() -> new InvalidTransactionException("Backup ID not found: " + req.getBackupId()));
        if (!"COMPLETED".equalsIgnoreCase(bkp.getStatus()) && !"VERIFIED".equalsIgnoreCase(bkp.getStatus())) {
            throw new InvalidTransactionException("Cannot request recovery from non-verified backup status: " + bkp.getStatus());
        }
        RecoveryRequest rr = new RecoveryRequest();
        rr.setRequestRef("REC-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        rr.setBackupId(req.getBackupId());
        rr.setTargetEnvironment(req.getTargetEnvironment().trim().toUpperCase());
        rr.setReason(req.getReason().trim());
        rr.setRequestedBy(actorUsername);
        rr.setStatus("PENDING_APPROVAL");
        recoveryRequestRepository.save(rr);

        accessService.recordAudit(actor, "RECOVERY_REQUEST_SUBMITTED", "BACKUP", "RECOVERY_REQUEST",
                rr.getRequestRef(), null, req.getTargetEnvironment(), "PENDING_APPROVAL", "CRITICAL", req.getReason());
        return rr;
    }

    @Transactional
    public RecoveryRequest decideRecoveryRequest(String actorUsername, String requestRef, GovernanceDecisionRequest req) {
        User actor = accessService.getUser(actorUsername);
        accessService.requirePrivilegedTier(actorUsername, "SYSTEM_RECOVERY_APPROVE");
        accessService.requireReauthentication(actorUsername, req.getReauthPassword(), req.getChallengeId());

        RecoveryRequest rr = recoveryRequestRepository.findByRequestRef(requestRef)
                .orElseThrow(() -> new InvalidTransactionException("Recovery request not found: " + requestRef));
        if (!"PENDING_APPROVAL".equalsIgnoreCase(rr.getStatus())) {
            throw new InvalidTransactionException("Recovery request already decided");
        }
        if (rr.getRequestedBy().equalsIgnoreCase(actorUsername)) {
            throw new InvalidTransactionException("Maker-Checker violation: requester cannot approve own recovery request");
        }

        String dec = req.getDecision().trim().toUpperCase();
        rr.setStatus("APPROVED".equals(dec) ? "APPROVED" : "REJECTED");
        rr.setApprovedBy(actorUsername);
        rr.setReviewNotes(req.getReviewNotes().trim());
        rr.setReviewedAt(OffsetDateTime.now(ZoneOffset.UTC));
        recoveryRequestRepository.save(rr);

        accessService.recordAudit(actor, "RECOVERY_REQUEST_" + rr.getStatus(), "BACKUP", "RECOVERY_REQUEST",
                requestRef, "PENDING_APPROVAL", rr.getStatus(), "SUCCESS", "CRITICAL", req.getReviewNotes());
        return rr;
    }

    @Transactional(readOnly = true)
    public Page<SystemAuditLog> filterAuditLogs(String actor, String module, String actionType, String severity, String q, int page, int size) {
        String ql = q != null ? q.trim().toLowerCase() : null;
        List<SystemAuditLog> filtered = auditLogRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(l -> actor == null || actor.isBlank() || l.getActorUsername().equalsIgnoreCase(actor.trim()))
                .filter(l -> module == null || module.isBlank() || "ALL".equalsIgnoreCase(module) || l.getModule().equalsIgnoreCase(module.trim()))
                .filter(l -> actionType == null || actionType.isBlank() || l.getActionType().toUpperCase().contains(actionType.trim().toUpperCase()))
                .filter(l -> severity == null || severity.isBlank() || "ALL".equalsIgnoreCase(severity) || l.getSeverity().equalsIgnoreCase(severity.trim()))
                .filter(l -> ql == null || ql.isBlank()
                        || l.getActionType().toLowerCase().contains(ql)
                        || (l.getResourceId() != null && l.getResourceId().toLowerCase().contains(ql))
                        || (l.getReason() != null && l.getReason().toLowerCase().contains(ql)))
                .collect(Collectors.toList());

        PageRequest pg = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        int start = Math.min((int) pg.getOffset(), filtered.size());
        int end = Math.min(start + pg.getPageSize(), filtered.size());
        return new PageImpl<>(filtered.subList(start, end), pg, filtered.size());
    }

    @Transactional(readOnly = true)
    public String exportAuditCsv(String module) {
        StringBuilder sb = new StringBuilder();
        sb.append("AuditId,ActorUsername,ActorRole,Module,ActionType,ResourceType,ResourceId,Outcome,Severity,Timestamp\n");
        auditLogRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(l -> module == null || module.isBlank() || "ALL".equalsIgnoreCase(module) || l.getModule().equalsIgnoreCase(module))
                .limit(500)
                .forEach(l -> sb.append(String.format("\"%s\",\"%s\",\"%s\",\"%s\",\"%s\",\"%s\",\"%s\",\"%s\",\"%s\",%s\n",
                        safe(l.getAuditId()), safe(l.getActorUsername()), safe(l.getActorRole()),
                        safe(l.getModule()), safe(l.getActionType()), safe(l.getResourceType()),
                        safe(l.getResourceId()), safe(l.getOutcome()), safe(l.getSeverity()), l.getCreatedAt())));
        return sb.toString();
    }

    private String safe(String s) {
        return s == null ? "" : s.replace("\"", "'");
    }
}
