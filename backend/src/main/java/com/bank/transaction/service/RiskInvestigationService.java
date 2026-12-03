package com.bank.transaction.service;

import com.bank.transaction.dto.risk.RiskWorkflowRequests;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class RiskInvestigationService {

    private static final Path EVIDENCE_ROOT = Paths.get("uploads", "risk-evidence").toAbsolutePath().normalize();

    private static final Map<String, Set<String>> VALID_TRANSITIONS = Map.of(
            "NEW", Set.of("ASSIGNED", "UNDER_INVESTIGATION", "ESCALATED"),
            "ASSIGNED", Set.of("UNDER_INVESTIGATION", "AWAITING_INFORMATION", "ESCALATED", "RESOLVED"),
            "UNDER_INVESTIGATION", Set.of("AWAITING_INFORMATION", "ESCALATED", "RESOLVED"),
            "AWAITING_INFORMATION", Set.of("UNDER_INVESTIGATION", "ESCALATED", "RESOLVED"),
            "ESCALATED", Set.of("UNDER_INVESTIGATION", "RESOLVED", "CLOSED"),
            "RESOLVED", Set.of("CLOSED", "UNDER_INVESTIGATION"),
            "CLOSED", Set.of()
    );

    private final RiskAccessService accessService;
    private final RiskInvestigationRepository investigationRepository;
    private final RiskCaseNoteRepository noteRepository;
    private final RiskEvidenceRepository evidenceRepository;
    private final RiskEscalationRepository escalationRepository;
    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final FraudAlertRepository fraudAlertRepository;

    public RiskInvestigationService(RiskAccessService accessService,
                                    RiskInvestigationRepository investigationRepository,
                                    RiskCaseNoteRepository noteRepository,
                                    RiskEvidenceRepository evidenceRepository,
                                    RiskEscalationRepository escalationRepository,
                                    CustomerRepository customerRepository,
                                    AccountRepository accountRepository,
                                    FraudAlertRepository fraudAlertRepository) {
        this.accessService = accessService;
        this.investigationRepository = investigationRepository;
        this.noteRepository = noteRepository;
        this.evidenceRepository = evidenceRepository;
        this.escalationRepository = escalationRepository;
        this.customerRepository = customerRepository;
        this.accountRepository = accountRepository;
        this.fraudAlertRepository = fraudAlertRepository;
    }

    @Transactional(readOnly = true)
    public Page<Map<String, Object>> searchCases(String username, String branchCodeParam,
                                                 String status, String severity, boolean mineOnly, String q, int page, int size) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        return investigationRepository.searchCases(
                branch.getId(),
                mineOnly ? username : null,
                status,
                severity,
                q,
                PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)))
        ).map(this::toCaseSummary);
    }

    @Transactional
    public Map<String, Object> createCase(String username, RiskWorkflowRequests.CreateCaseRequest req) {
        User actor = accessService.getUser(username);
        Branch branch = accessService.resolveAuthorizedBranch(username, null);

        Customer customer = null;
        if (req.getCustomerNumber() != null && !req.getCustomerNumber().isBlank()) {
            customer = customerRepository.findByCustomerNumber(req.getCustomerNumber().trim())
                    .orElseThrow(() -> new InvalidTransactionException("Customer not found: " + req.getCustomerNumber()));
            accessService.assertBranchAccess(username, customer.getBranch());
            branch = customer.getBranch();
        }
        Account account = null;
        if (req.getAccountNumber() != null && !req.getAccountNumber().isBlank()) {
            account = accountRepository.findByAccountNumber(req.getAccountNumber().trim())
                    .orElseThrow(() -> new InvalidTransactionException("Account not found: " + req.getAccountNumber()));
            accessService.assertBranchAccess(username, account.getBranch());
            branch = account.getBranch();
        }
        FraudAlert alert = null;
        if (req.getLinkedAlertId() != null) {
            alert = fraudAlertRepository.findById(req.getLinkedAlertId()).orElse(null);
        }

        String assignee = req.getAssignedAnalyst() != null && !req.getAssignedAnalyst().isBlank()
                ? req.getAssignedAnalyst().trim() : username;

        RiskInvestigation inv = new RiskInvestigation();
        inv.setCaseId("CASE-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        inv.setTitle(req.getTitle().trim());
        inv.setCustomer(customer);
        inv.setAccount(account);
        inv.setBranch(branch);
        inv.setLinkedTransactionId(req.getTransactionId());
        inv.setLinkedAlert(alert);
        inv.setRiskCategory(req.getRiskCategory().trim().toUpperCase());
        inv.setSeverity(RiskLevel.valueOf(req.getSeverity().trim().toUpperCase()));
        inv.setAssignedAnalyst(assignee);
        inv.setStatus(req.getAssignedAnalyst() != null && !req.getAssignedAnalyst().isBlank() ? "ASSIGNED" : "NEW");
        inv.setFindings(req.getInitialFindings());
        inv.setCreatedBy(username);
        inv.setDeadlineAt(OffsetDateTime.now(ZoneOffset.UTC).plusDays(3));
        RiskInvestigation saved = investigationRepository.save(inv);

        accessService.recordAudit(branch, actor, "CASE_CREATED", "INVESTIGATION", saved.getCaseId(),
                "SUCCESS", req.getTitle(), "Category=" + saved.getRiskCategory());

        return toCaseSummary(saved);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getCaseWorkspace(String username, String caseId) {
        RiskInvestigation inv = investigationRepository.findByCaseId(caseId)
                .orElseThrow(() -> new InvalidTransactionException("Investigation case not found: " + caseId));
        accessService.assertBranchAccess(username, inv.getBranch());

        Map<String, Object> out = new LinkedHashMap<>(toCaseSummary(inv));
        out.put("notes", noteRepository.findByInvestigationIdOrderByCreatedAtDesc(inv.getId()).stream().map(n -> {
            Map<String, Object> nm = new LinkedHashMap<>();
            nm.put("id", n.getId());
            nm.put("authorUsername", n.getAuthorUsername());
            nm.put("noteType", n.getNoteType());
            nm.put("content", n.getContent());
            nm.put("createdAt", n.getCreatedAt());
            return nm;
        }).collect(Collectors.toList()));
        out.put("evidence", evidenceRepository.findByInvestigationIdOrderByUploadedAtDesc(inv.getId()).stream().map(e -> {
            Map<String, Object> em = new LinkedHashMap<>();
            em.put("evidenceId", e.getEvidenceId());
            em.put("fileName", e.getFileName());
            em.put("contentType", e.getContentType());
            em.put("fileSize", e.getFileSize());
            em.put("uploadedBy", e.getUploadedBy());
            em.put("description", e.getDescription());
            em.put("uploadedAt", e.getUploadedAt());
            return em;
        }).collect(Collectors.toList()));
        return out;
    }

    @Transactional
    public Map<String, Object> transitionCase(String username, String caseId, RiskWorkflowRequests.CaseTransitionRequest req) {
        User actor = accessService.getUser(username);
        RiskInvestigation inv = investigationRepository.findByCaseId(caseId)
                .orElseThrow(() -> new InvalidTransactionException("Investigation case not found: " + caseId));
        accessService.assertBranchAccess(username, inv.getBranch());

        String current = inv.getStatus();
        String next = req.getStatus().trim().toUpperCase();
        Set<String> allowed = VALID_TRANSITIONS.getOrDefault(current, Set.of());
        if (!allowed.contains(next)) {
            throw new InvalidTransactionException("Invalid investigation state transition: " + current + " -> " + next);
        }

        inv.setStatus(next);
        if (req.getAssignedAnalyst() != null && !req.getAssignedAnalyst().isBlank()) {
            inv.setAssignedAnalyst(req.getAssignedAnalyst().trim());
        }
        if (req.getFindings() != null && !req.getFindings().isBlank()) {
            inv.setFindings(req.getFindings().trim());
        }
        if (req.getRecommendedAction() != null && !req.getRecommendedAction().isBlank()) {
            inv.setRecommendedAction(req.getRecommendedAction().trim());
        }
        if ("CLOSED".equals(next)) {
            inv.setClosedAt(OffsetDateTime.now(ZoneOffset.UTC));
        }
        investigationRepository.save(inv);

        RiskCaseNote sysNote = new RiskCaseNote();
        sysNote.setInvestigation(inv);
        sysNote.setAuthorUsername(username);
        sysNote.setNoteType("STATUS_CHANGE");
        sysNote.setContent("Transitioned " + current + " -> " + next + ": " + req.getReason());
        noteRepository.save(sysNote);

        if ("ESCALATED".equals(next)) {
            RiskEscalation esc = new RiskEscalation();
            esc.setEscalationRef("RSK-CASE-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
            esc.setBranch(inv.getBranch());
            esc.setEntityType("INVESTIGATION");
            esc.setEntityRef(caseId);
            esc.setEscalatedBy(username);
            esc.setEscalatedTo(req.getEscalateTo() != null ? req.getEscalateTo() : "COMPLIANCE_COMMITTEE");
            esc.setPriority(inv.getSeverity().name());
            esc.setReason(req.getReason());
            escalationRepository.save(esc);
        }

        accessService.recordAudit(inv.getBranch(), actor, "CASE_STATUS_" + next, "INVESTIGATION",
                caseId, "SUCCESS", req.getReason(), current + " -> " + next);

        return toCaseSummary(inv);
    }

    @Transactional
    public Map<String, Object> addNote(String username, String caseId, RiskWorkflowRequests.CaseNoteRequest req) {
        User actor = accessService.getUser(username);
        RiskInvestigation inv = investigationRepository.findByCaseId(caseId)
                .orElseThrow(() -> new InvalidTransactionException("Investigation case not found: " + caseId));
        accessService.assertBranchAccess(username, inv.getBranch());

        RiskCaseNote note = new RiskCaseNote();
        note.setInvestigation(inv);
        note.setAuthorUsername(username);
        note.setNoteType(req.getNoteType() != null ? req.getNoteType().toUpperCase() : "NOTE");
        note.setContent(req.getContent().trim());
        RiskCaseNote saved = noteRepository.save(note);

        accessService.recordAudit(inv.getBranch(), actor, "CASE_NOTE_ADDED", "INVESTIGATION", caseId,
                "SUCCESS", req.getNoteType(), "NoteId=" + saved.getId());

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", saved.getId());
        m.put("authorUsername", saved.getAuthorUsername());
        m.put("noteType", saved.getNoteType());
        m.put("content", saved.getContent());
        m.put("createdAt", saved.getCreatedAt());
        return m;
    }

    @Transactional
    public Map<String, Object> uploadEvidence(String username, String caseId, MultipartFile file, String description) {
        User actor = accessService.getUser(username);
        RiskInvestigation inv = investigationRepository.findByCaseId(caseId)
                .orElseThrow(() -> new InvalidTransactionException("Investigation case not found: " + caseId));
        accessService.assertBranchAccess(username, inv.getBranch());

        if (file == null || file.isEmpty()) {
            throw new InvalidTransactionException("Evidence file is empty");
        }
        String cleanName = Paths.get(Objects.requireNonNullElse(file.getOriginalFilename(), "evidence.bin"))
                .getFileName().toString().replaceAll("[^a-zA-Z0-9._-]", "_");
        String evidenceId = "EVD-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
        Path caseDir = EVIDENCE_ROOT.resolve(inv.getCaseId()).normalize();
        if (!caseDir.startsWith(EVIDENCE_ROOT)) {
            throw new InvalidTransactionException("Invalid storage path");
        }
        String storageKey = inv.getCaseId() + "/" + evidenceId + "_" + cleanName;
        Path targetFile = EVIDENCE_ROOT.resolve(storageKey).normalize();
        if (!targetFile.startsWith(caseDir)) {
            throw new InvalidTransactionException("Path traversal blocked");
        }
        try {
            Files.createDirectories(caseDir);
            Files.copy(file.getInputStream(), targetFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new InvalidTransactionException("Unable to store evidence artifact cleanly");
        }

        RiskEvidence ev = new RiskEvidence();
        ev.setEvidenceId(evidenceId);
        ev.setInvestigation(inv);
        ev.setFileName(cleanName);
        ev.setContentType(Objects.requireNonNullElse(file.getContentType(), "application/octet-stream"));
        ev.setFileSize(file.getSize());
        ev.setStorageKey(storageKey);
        ev.setUploadedBy(username);
        ev.setDescription(description);
        evidenceRepository.save(ev);

        accessService.recordAudit(inv.getBranch(), actor, "EVIDENCE_UPLOADED", "INVESTIGATION", caseId,
                "SUCCESS", description, "EvidenceId=" + evidenceId);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("evidenceId", evidenceId);
        out.put("fileName", cleanName);
        out.put("fileSize", ev.getFileSize());
        out.put("uploadedAt", ev.getUploadedAt());
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> loadEvidenceResource(String username, String evidenceId) {
        RiskEvidence ev = evidenceRepository.findByEvidenceId(evidenceId)
                .orElseThrow(() -> new InvalidTransactionException("Evidence not found: " + evidenceId));
        accessService.assertBranchAccess(username, ev.getInvestigation().getBranch());

        Path resolved = EVIDENCE_ROOT.resolve(ev.getStorageKey()).normalize();
        if (!resolved.startsWith(EVIDENCE_ROOT)) {
            throw new InvalidTransactionException("Invalid evidence reference");
        }
        try {
            Resource res = new UrlResource(resolved.toUri());
            if (!res.exists() || !res.isReadable()) {
                throw new InvalidTransactionException("Evidence artifact unavailable");
            }
            return Map.of("resource", res, "fileName", ev.getFileName(), "contentType", ev.getContentType());
        } catch (IOException ex) {
            throw new InvalidTransactionException("Unable to read evidence artifact");
        }
    }

    private Map<String, Object> toCaseSummary(RiskInvestigation c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("caseId", c.getCaseId());
        m.put("title", c.getTitle());
        m.put("customerNumber", c.getCustomer() != null ? c.getCustomer().getCustomerNumber() : null);
        m.put("maskedAccount", c.getAccount() != null ? accessService.maskAccountNumber(c.getAccount().getAccountNumber()) : null);
        m.put("branchCode", c.getBranch() != null ? c.getBranch().getBranchCode() : null);
        m.put("linkedTransactionId", c.getLinkedTransactionId());
        m.put("linkedAlertId", c.getLinkedAlert() != null ? c.getLinkedAlert().getId() : null);
        m.put("riskCategory", c.getRiskCategory());
        m.put("severity", c.getSeverity() != null ? c.getSeverity().name() : "MEDIUM");
        m.put("assignedAnalyst", c.getAssignedAnalyst());
        m.put("status", c.getStatus());
        m.put("findings", c.getFindings());
        m.put("recommendedAction", c.getRecommendedAction());
        m.put("createdBy", c.getCreatedBy());
        m.put("deadlineAt", c.getDeadlineAt());
        m.put("closedAt", c.getClosedAt());
        m.put("createdAt", c.getCreatedAt());
        m.put("updatedAt", c.getUpdatedAt());
        return m;
    }
}
