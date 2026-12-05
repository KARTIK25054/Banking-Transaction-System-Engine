package com.bank.transaction.simulation;

import com.bank.transaction.repository.AccountRepository;
import com.bank.transaction.repository.AccountTransactionLimitRepository;
import com.bank.transaction.repository.CustomerRepository;
import com.bank.transaction.service.DatabaseConsistencyVerifier;
import com.bank.transaction.service.SimulationDataManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@DisplayName("Simulation Safety Guard & Consistency Verifier Unit Tests")
class SimulationDataAndVerifierUnitTest {

    @Test
    @DisplayName("Should block simulation execution against non-isolated production database URL")
    void assertIsolatedEnvironment_ProductionUrl_ThrowsIllegalState() throws Exception {
        DataSource ds = mock(DataSource.class);
        Connection conn = mock(Connection.class);
        DatabaseMetaData meta = mock(DatabaseMetaData.class);
        when(ds.getConnection()).thenReturn(conn);
        when(conn.getMetaData()).thenReturn(meta);
        when(meta.getURL()).thenReturn("jdbc:postgresql://prod-host:5432/banking_db");

        SimulationDataManager manager = new SimulationDataManager(
                ds, mock(JdbcTemplate.class), mock(CustomerRepository.class),
                mock(AccountRepository.class), mock(AccountTransactionLimitRepository.class), false);

        IllegalStateException ex = assertThrows(IllegalStateException.class, manager::assertIsolatedEnvironment);
        assertTrue(ex.getMessage().contains("Safety abort"));
    }

    @Test
    @DisplayName("Should allow isolated Testcontainers or simulation database URL")
    void assertIsolatedEnvironment_IsolatedUrl_Permitted() throws Exception {
        DataSource ds = mock(DataSource.class);
        Connection conn = mock(Connection.class);
        DatabaseMetaData meta = mock(DatabaseMetaData.class);
        when(ds.getConnection()).thenReturn(conn);
        when(conn.getMetaData()).thenReturn(meta);
        when(meta.getURL()).thenReturn("jdbc:postgresql://localhost:55123/banking_sim_test");

        SimulationDataManager manager = new SimulationDataManager(
                ds, mock(JdbcTemplate.class), mock(CustomerRepository.class),
                mock(AccountRepository.class), mock(AccountTransactionLimitRepository.class), false);

        assertEquals("jdbc:postgresql://localhost:55123/banking_sim_test", manager.assertIsolatedEnvironment());
    }

    @Test
    @DisplayName("Should flag broken invariant when balance sum drifts from expected net cashflow")
    void verifySimulationRun_DriftedBalance_FailsInvariant() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        DatabaseConsistencyVerifier verifier = new DatabaseConsistencyVerifier(jdbc);

        // Order of queryForObject calls:
        // 1..11 Long queries -> 100 committed, 30 dep, 30 wd, 40 xfer, 100 audit, 2 failed, 140 outbox, 0 dup, 0 invalid, 0 broken, 0 neg
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class)))
                .thenReturn(100L, 30L, 30L, 40L, 100L, 2L, 140L, 0L, 0L, 0L, 0L);

        // BigDecimal queries: sumDeposits=3000, sumWithdrawals=1000, actualPool=99999 (drift!), frozen=10000
        when(jdbc.queryForObject(anyString(), eq(BigDecimal.class), any(Object[].class)))
                .thenReturn(new BigDecimal("3000.00"), new BigDecimal("1000.00"),
                        new BigDecimal("101999.00"), new BigDecimal("10000.00"));

        SimulationDataManager.SimulationDataset dataset = new SimulationDataManager.SimulationDataset(
                List.of("ACC_SIM_001", "ACC_SIM_002"), "ACC_SIM_LOW", "ACC_SIM_FRZ",
                new BigDecimal("90000.00"), new BigDecimal("50.00"), new BigDecimal("10000.00"), "test");

        DatabaseConsistencyVerifier.ConsistencyReport report = verifier.verifySimulationRun("RUN-1", dataset);

        assertFalse(report.balancedInvariantPassed());
        assertEquals(0, new BigDecimal("102050.00").compareTo(report.expectedPoolBalance()));
    }
}
