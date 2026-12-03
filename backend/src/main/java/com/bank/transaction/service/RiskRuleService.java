package com.bank.transaction.service;

import com.bank.transaction.dto.risk.RiskWorkflowRequests;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class RiskRuleService {

    private final RiskAccessService accessService;
    private final RiskRuleRepository ruleRepository;
    private final RiskRuleChangeRequestRepository changeRequestRepository;
    private final RiskAssessmentRepository riskAssessmentRepository;
    private final FraudAlertRepository fraudAlertRepository;

    public RiskRuleService(RiskAccessService accessService,
                           RiskRuleRepository ruleRepository,
                           RiskRuleChangeRequestRepository changeRequestRepository,
                           RiskAssessmentRepository riskAssessmentRepository,
                           FraudAlertRepository fraudAlertRepository) {
        this.accessService = accessService;
        this.ruleRepository = ruleRepository;
        this.changeRequestRepository = changeRequestRepository;
        this.riskAssessmentRepository = riskAssessmentRepository;
        this.fraudAlertRepository = fraudAlertRepository;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listRulesAndRequests(String username, String branchCodeParam) {
        Branch branch = accessService.resolveAuthorizedBranch(username, branchCodeParam);
        List<RiskAssessment> allAssessments = riskAssessmentRepository.findAll();
        List<FraudAlert> allAlerts = fraudAlertRepository.findAll();

        List<Map<String, Object>> rules = ruleRepository.findAll().stream().map(r -> {
            long triggers = allAssessments.stream()
                    .filter(a -> a.getTriggeredRule() != null && a.getTriggeredRule().contains(r.getRuleCode().replace("_SINGLE_TXN", "")))
                    .count();
            long falsePositives = allAlerts.stream()
                    .filter(fa -> fa.getStatus() == FraudAlertStatus.DISMISSED
                            && fa.getRiskAssessment() != null
                            && fa.getRiskAssessment().getTriggeredRule() != null
                            && fa.getRiskAssessment().getTriggeredRule().contains(r.getDetectionCategory()))
                    .count();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("ruleCode", r.getRuleCode());
            m.put("ruleName", r.getRuleName());
            m.put("description", r.getDescription());
            m.put("detectionCategory", r.getDetectionCategory());
            m.put("severity", r.getSeverity());
            m.put("thresholdSummary", r.getThresholdSummary());
            m.put("enabled", r.isEnabled());
            m.put("ruleOwner", r.getRuleOwner());
            m.put("updatedAt", r.getUpdatedAt());
            m.put("triggeredCount", triggers);
            m.put("falsePositiveCount", falsePositives);
            return m;
        }).collect(Collectors.toList());

        List<RiskRuleChangeRequest> reqs = accessService.isCrossBranchAuthorized(username)
                ? changeRequestRepository.findAllByOrderByCreatedAtDesc()
                : changeRequestRepository.findByBranchIdOrderByCreatedAtDesc(branch.getId());

        List<Map<String, Object>> requestDtos = reqs.stream().map(this::toReqMap).collect(Collectors.toList());
        User actor = accessService.getUser(username);
        boolean canApproveRuleChanges = actor.getRoles().stream()
                .flatMap(r -> r.getPermissions().stream())
                .anyMatch(p -> "RISK_RULE_CHANGE_APPROVE".equals(p.getName()));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("rules", rules);
        out.put("changeRequests", requestDtos);
        out.put("canApproveRuleChanges", canApproveRuleChanges);
        return out;
    }

    @Transactional
    public Map<String, Object> submitRuleChangeRequest(String username, Long ruleId, RiskWorkflowRequests.RuleChangeProposalRequest req) {
        User actor = accessService.getUser(username);
        Branch branch = accessService.resolveAuthorizedBranch(username, null);
        RiskRule rule = ruleRepository.findById(ruleId)
                .orElseThrow(() -> new InvalidTransactionException("Risk rule not found: " + ruleId));

        RiskRuleChangeRequest proposal = new RiskRuleChangeRequest();
        proposal.setRequestRef("RUL-CHG-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        proposal.setRule(rule);
        proposal.setBranch(branch);
        proposal.setProposedThreshold(req.getProposedThreshold().trim());
        proposal.setProposedEnabled(req.isProposedEnabled());
        proposal.setJustification(req.getJustification().trim());
        proposal.setStatus("PENDING_APPROVAL");
        proposal.setRequestedBy(username);
        RiskRuleChangeRequest saved = changeRequestRepository.save(proposal);

        accessService.recordAudit(branch, actor, "RULE_CHANGE_PROPOSED", "RISK_RULE", rule.getRuleCode(),
                "PENDING_APPROVAL", req.getJustification(), "RequestRef=" + saved.getRequestRef());
        return toReqMap(saved);
    }

    @Transactional
    public Map<String, Object> decideRuleChangeRequest(String username, String requestRef, RiskWorkflowRequests.RuleChangeDecisionRequest req) {
        User actor = accessService.getUser(username);
        RiskRuleChangeRequest proposal = changeRequestRepository.findByRequestRef(requestRef)
                .orElseThrow(() -> new InvalidTransactionException("Rule change proposal not found: " + requestRef));
        accessService.assertNotSelfApproval(username, proposal.getRequestedBy(), "risk rule change proposal");

        String decision = req.getDecision().trim().toUpperCase();
        if (!Set.of("APPROVED", "REJECTED").contains(decision)) {
            throw new InvalidTransactionException("Decision must be APPROVED or REJECTED");
        }
        proposal.setStatus(decision);
        proposal.setReviewedBy(username);
        proposal.setReviewNotes(req.getReviewNotes());
        proposal.setReviewedAt(OffsetDateTime.now(ZoneOffset.UTC));
        changeRequestRepository.save(proposal);

        if ("APPROVED".equals(decision)) {
            RiskRule rule = proposal.getRule();
            rule.setThresholdSummary(proposal.getProposedThreshold());
            rule.setEnabled(proposal.isProposedEnabled());
            rule.setUpdatedBy(username);
            rule.setUpdatedAt(OffsetDateTime.now(ZoneOffset.UTC));
            ruleRepository.save(rule);
        }

        accessService.recordAudit(proposal.getBranch(), actor, "RULE_CHANGE_" + decision, "RISK_RULE",
                proposal.getRule().getRuleCode(), "SUCCESS", req.getReviewNotes(), "RequestRef=" + requestRef);
        return toReqMap(proposal);
    }

    private Map<String, Object> toReqMap(RiskRuleChangeRequest r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("requestRef", r.getRequestRef());
        m.put("ruleCode", r.getRule() != null ? r.getRule().getRuleCode() : null);
        m.put("ruleName", r.getRule() != null ? r.getRule().getRuleName() : null);
        m.put("proposedThreshold", r.getProposedThreshold());
        m.put("proposedEnabled", r.isProposedEnabled());
        m.put("justification", r.getJustification());
        m.put("status", r.getStatus());
        m.put("requestedBy", r.getRequestedBy());
        m.put("reviewedBy", r.getReviewedBy());
        m.put("reviewNotes", r.getReviewNotes());
        m.put("createdAt", r.getCreatedAt());
        return m;
    }
}
