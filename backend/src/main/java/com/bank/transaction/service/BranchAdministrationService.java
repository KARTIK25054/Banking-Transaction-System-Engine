package com.bank.transaction.service;

import com.bank.transaction.dto.sysadmin.SystemAdminWorkflowDtos.BranchAdminRequest;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.Branch;
import com.bank.transaction.model.User;
import com.bank.transaction.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class BranchAdministrationService {

    private final BranchRepository branchRepository;
    private final TellerProfileRepository tellerProfileRepository;
    private final LoanOfficerProfileRepository loanOfficerProfileRepository;
    private final BranchManagerProfileRepository branchManagerProfileRepository;
    private final RiskAnalystProfileRepository riskAnalystProfileRepository;
    private final SystemAccessService accessService;

    public BranchAdministrationService(BranchRepository branchRepository,
                                       TellerProfileRepository tellerProfileRepository,
                                       LoanOfficerProfileRepository loanOfficerProfileRepository,
                                       BranchManagerProfileRepository branchManagerProfileRepository,
                                       RiskAnalystProfileRepository riskAnalystProfileRepository,
                                       SystemAccessService accessService) {
        this.branchRepository = branchRepository;
        this.tellerProfileRepository = tellerProfileRepository;
        this.loanOfficerProfileRepository = loanOfficerProfileRepository;
        this.branchManagerProfileRepository = branchManagerProfileRepository;
        this.riskAnalystProfileRepository = riskAnalystProfileRepository;
        this.accessService = accessService;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listBranchesTechnicalView() {
        return branchRepository.findAll().stream().map(this::toTechnicalBranchMap).collect(Collectors.toList());
    }

    @Transactional
    public Map<String, Object> createBranch(String actorUsername, BranchAdminRequest req) {
        User actor = accessService.getUser(actorUsername);
        String code = req.getBranchCode() != null && !req.getBranchCode().isBlank()
                ? req.getBranchCode().trim().toUpperCase()
                : "BR" + String.format("%03d", branchRepository.count() + 1);
        if (branchRepository.findByBranchCode(code).isPresent()) {
            throw new InvalidTransactionException("Branch code already exists: " + code);
        }

        Branch b = new Branch();
        b.setBranchCode(code);
        b.setBranchName(req.getBranchName().trim());
        b.setCity(req.getCity().trim());
        b.setIfscCode(req.getIfscCode().trim().toUpperCase());
        b.setStatus("ACTIVE");
        b.setOperatingHours(req.getOperatingHours().trim());
        b.setOperationalStatus(req.getOperationalStatus().trim().toUpperCase());
        Branch saved = branchRepository.save(b);

        accessService.recordAudit(actor, "BRANCH_CREATED", "BRANCH_ADMIN", "BRANCH",
                saved.getBranchCode(), null, saved.getBranchName() + " (" + saved.getIfscCode() + ")",
                "SUCCESS", "HIGH", req.getReason());
        return toTechnicalBranchMap(saved);
    }

    @Transactional
    public Map<String, Object> updateBranchTechnicalConfig(String actorUsername, String branchCode, BranchAdminRequest req) {
        User actor = accessService.getUser(actorUsername);
        Branch b = branchRepository.findByBranchCode(branchCode.trim().toUpperCase())
                .orElseThrow(() -> new InvalidTransactionException("Branch not found: " + branchCode));

        String prev = b.getBranchName() + " | " + b.getOperatingHours() + " | " + b.getOperationalStatus();
        b.setBranchName(req.getBranchName().trim());
        b.setCity(req.getCity().trim());
        b.setIfscCode(req.getIfscCode().trim().toUpperCase());
        if (req.getOperatingHours() != null && !req.getOperatingHours().isBlank()) {
            b.setOperatingHours(req.getOperatingHours().trim());
        }
        if (req.getOperationalStatus() != null && !req.getOperationalStatus().isBlank()) {
            b.setOperationalStatus(req.getOperationalStatus().trim().toUpperCase());
        }
        // Notice: vaultCashBalance, dailyCashLimit, delegatedLoanApprovalLimit are strictly preserved untouched
        branchRepository.save(b);

        String next = b.getBranchName() + " | " + b.getOperatingHours() + " | " + b.getOperationalStatus();
        accessService.recordAudit(actor, "BRANCH_TECH_UPDATED", "BRANCH_ADMIN", "BRANCH",
                branchCode, prev, next, "SUCCESS", "INFO", req.getReason());
        return toTechnicalBranchMap(b);
    }

    @Transactional
    public Map<String, Object> toggleBranchAccess(String actorUsername, String branchCode, boolean active, String reason) {
        User actor = accessService.getUser(actorUsername);
        Branch b = branchRepository.findByBranchCode(branchCode.trim().toUpperCase())
                .orElseThrow(() -> new InvalidTransactionException("Branch not found: " + branchCode));
        String prev = b.getStatus() + "/" + b.getOperationalStatus();
        b.setStatus(active ? "ACTIVE" : "INACTIVE");
        b.setOperationalStatus(active ? "OPEN" : "RESTRICTED");
        branchRepository.save(b);

        accessService.recordAudit(actor, active ? "BRANCH_ACTIVATED" : "BRANCH_DEACTIVATED", "BRANCH_ADMIN",
                "BRANCH", branchCode, prev, b.getStatus() + "/" + b.getOperationalStatus(), "SUCCESS", "HIGH", reason);
        return toTechnicalBranchMap(b);
    }

    private Map<String, Object> toTechnicalBranchMap(Branch b) {
        long tellerCount = tellerProfileRepository.findByBranchId(b.getId()).size();
        long loanOfficerCount = loanOfficerProfileRepository.findByBranchId(b.getId()).size();
        long mgrCount = branchManagerProfileRepository.findByBranchIdWithDetails(b.getId()).size();
        long riskCount = riskAnalystProfileRepository.findByBranchId(b.getId()).size();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("branchCode", b.getBranchCode());
        m.put("branchName", b.getBranchName());
        m.put("city", b.getCity());
        m.put("ifscCode", b.getIfscCode());
        m.put("status", b.getStatus());
        m.put("operatingHours", b.getOperatingHours());
        m.put("operationalStatus", b.getOperationalStatus());
        m.put("assignedEmployees", tellerCount + loanOfficerCount + mgrCount + riskCount);
        m.put("tellers", tellerCount);
        m.put("loanOfficers", loanOfficerCount);
        m.put("managers", mgrCount);
        m.put("riskAnalysts", riskCount);
        m.put("updatedAt", b.getUpdatedAt());
        return m;
    }
}
