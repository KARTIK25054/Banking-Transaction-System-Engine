package com.bank.transaction.fraud;

import com.bank.transaction.common.TestDataFactory;
import com.bank.transaction.dto.FraudAlertResponse;
import com.bank.transaction.dto.FraudAlertReviewRequest;
import com.bank.transaction.dto.FraudSummaryResponse;
import com.bank.transaction.exception.InvalidTransactionException;
import com.bank.transaction.model.*;
import com.bank.transaction.repository.FraudAlertRepository;
import com.bank.transaction.repository.RiskAssessmentRepository;
import com.bank.transaction.service.FraudServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("FraudDetectionEngine & FraudService Unit Tests")
class FraudDetectionServiceTest {

    @Mock private FraudAlertRepository fraudAlertRepository;
    @Mock private RiskAssessmentRepository riskAssessmentRepository;

    @Test
    @DisplayName("Should clamp combined fraud rule scores at 100, classify CRITICAL, and raise FraudAlert")
    void evaluateTransaction_HighScore_ClampsScoreAndRaisesAlert() {
        FraudRule r1 = mock(FraudRule.class);
        FraudRule r2 = mock(FraudRule.class);
        FraudRule brokenRule = mock(FraudRule.class);

        when(r1.evaluate(any())).thenReturn(FraudRuleResult.trigger("HIGH_AMOUNT", 70, "Exceeds threshold"));
        when(r2.evaluate(any())).thenReturn(FraudRuleResult.trigger("VELOCITY", 55, "Rapid burst"));
        when(brokenRule.getRuleName()).thenReturn("BROKEN_RULE");
        when(brokenRule.evaluate(any())).thenThrow(new IllegalStateException("Transient rule failure"));

        when(riskAssessmentRepository.save(any(RiskAssessment.class))).thenAnswer(inv -> inv.getArgument(0));

        RuleBasedFraudDetectionEngine engine = new RuleBasedFraudDetectionEngine(
                List.of(r1, r2, brokenRule), riskAssessmentRepository, fraudAlertRepository);

        Customer cust = TestDataFactory.customer(1L, "C1", TestDataFactory.user(1L, "u1", RoleName.CUSTOMER));
        Account src = TestDataFactory.activeAccount(10L, "ACC_SRC", cust, new BigDecimal("500000.00"));
        FraudEvaluationContext context = new FraudEvaluationContext("TXN_FRD_1", src, null, TransactionType.WITHDRAWAL, new BigDecimal("250000.00"), "u1");

        RiskAssessment assessment = engine.evaluateTransaction(context);

        assertEquals(100, assessment.getRiskScore());
        assertEquals(RiskLevel.CRITICAL, assessment.getRiskLevel());
        assertTrue(assessment.getTriggeredRule().contains("HIGH_AMOUNT"));
        verify(fraudAlertRepository).save(any(FraudAlert.class));
    }

    @Test
    @DisplayName("Should record LOW assessment without raising FraudAlert when no rule triggers")
    void evaluateTransaction_NoRulesTriggered_RecordsLowWithoutAlert() {
        FraudRule passingRule = mock(FraudRule.class);
        when(passingRule.evaluate(any())).thenReturn(FraudRuleResult.pass());
        when(riskAssessmentRepository.save(any(RiskAssessment.class))).thenAnswer(inv -> inv.getArgument(0));

        RuleBasedFraudDetectionEngine engine = new RuleBasedFraudDetectionEngine(
                List.of(passingRule), riskAssessmentRepository, fraudAlertRepository);

        RiskAssessment assessment = engine.evaluateTransaction(
                new FraudEvaluationContext("TXN_CLEAN", null, null, TransactionType.DEPOSIT, BigDecimal.TEN, "u1"));

        assertEquals(0, assessment.getRiskScore());
        assertEquals(RiskLevel.LOW, assessment.getRiskLevel());
        assertEquals("NONE", assessment.getTriggeredRule());
        verifyNoInteractions(fraudAlertRepository);
    }

    @Test
    @DisplayName("Should update FraudAlert status, resolvedBy, and resolvedAt on analyst resolution")
    void reviewAlert_ResolvedStatus_SetsTimestampAndAuditor() {
        FraudServiceImpl fraudService = new FraudServiceImpl(fraudAlertRepository, riskAssessmentRepository);
        RiskAssessment assessment = new RiskAssessment("TXN_A", 10L, 65, RiskLevel.HIGH, "VELOCITY", "Velocity alert");
        FraudAlert alert = new FraudAlert(assessment, "TXN_A", 10L);
        alert.setId(5L);

        when(fraudAlertRepository.findById(5L)).thenReturn(Optional.of(alert));
        when(fraudAlertRepository.save(any(FraudAlert.class))).thenAnswer(inv -> inv.getArgument(0));

        FraudAlertResponse response = fraudService.reviewAlert(5L, "risk_analyst",
                new FraudAlertReviewRequest(FraudAlertStatus.RESOLVED, "Verified with customer"));

        assertEquals(FraudAlertStatus.RESOLVED, response.getStatus());
        assertEquals("risk_analyst", response.getResolvedBy());
        assertNotNull(response.getResolvedAt());
    }

    @Test
    @DisplayName("Should aggregate alert and risk assessment metrics into FraudSummaryResponse")
    void getFraudSummary_AggregatesRepositoryCounts() {
        FraudServiceImpl fraudService = new FraudServiceImpl(fraudAlertRepository, riskAssessmentRepository);
        when(fraudAlertRepository.count()).thenReturn(15L);
        when(fraudAlertRepository.countByStatus(FraudAlertStatus.NEW)).thenReturn(4L);
        when(fraudAlertRepository.countByStatus(FraudAlertStatus.UNDER_REVIEW)).thenReturn(3L);
        when(fraudAlertRepository.countByStatus(FraudAlertStatus.RESOLVED)).thenReturn(6L);
        when(fraudAlertRepository.countByStatus(FraudAlertStatus.DISMISSED)).thenReturn(2L);
        when(riskAssessmentRepository.countByRiskLevel(RiskLevel.LOW)).thenReturn(8L);
        when(riskAssessmentRepository.countByRiskLevel(RiskLevel.MEDIUM)).thenReturn(4L);
        when(riskAssessmentRepository.countByRiskLevel(RiskLevel.HIGH)).thenReturn(2L);
        when(riskAssessmentRepository.countByRiskLevel(RiskLevel.CRITICAL)).thenReturn(1L);

        FraudSummaryResponse summary = fraudService.getFraudSummary();

        assertEquals(15L, summary.getTotalAlerts());
        assertEquals(4L, summary.getNewAlerts());
        assertEquals(1L, summary.getCriticalRiskAssessments());
    }

    @Test
    @DisplayName("Should throw InvalidTransactionException when reviewing missing fraud alert")
    void reviewAlert_MissingAlert_ThrowsException() {
        FraudServiceImpl fraudService = new FraudServiceImpl(fraudAlertRepository, riskAssessmentRepository);
        when(fraudAlertRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(InvalidTransactionException.class,
                () -> fraudService.reviewAlert(999L, "analyst", new FraudAlertReviewRequest(FraudAlertStatus.DISMISSED, "Missing")));
    }
}
