package com.bank.transaction.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.time.OffsetDateTime;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@DisplayName("HealthController MockMvc Tests")
class HealthControllerTest {

    @Test
    @DisplayName("Should return 200 UP with database metadata when connection succeeds")
    void checkDatabaseHealth_HealthyConnection_Returns200Up() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        Connection connection = mock(Connection.class);
        DatabaseMetaData metaData = mock(DatabaseMetaData.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getMetaData()).thenReturn(metaData);
        when(metaData.getDatabaseProductName()).thenReturn("PostgreSQL");
        when(metaData.getDatabaseProductVersion()).thenReturn("16.4");
        when(metaData.getUserName()).thenReturn("test_user");
        when(jdbcTemplate.queryForObject("SELECT CURRENT_TIMESTAMP", OffsetDateTime.class))
                .thenReturn(OffsetDateTime.now());

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new HealthController(dataSource, jdbcTemplate)).build();

        mockMvc.perform(get("/api/health/db"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.databaseProduct").value("PostgreSQL"));
    }

    @Test
    @DisplayName("Should return 503 DOWN when DataSource fails to open connection")
    void checkDatabaseHealth_ConnectionFailure_Returns503Down() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(dataSource.getConnection()).thenThrow(new SQLException("Connection refused"));

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new HealthController(dataSource, jdbcTemplate)).build();

        mockMvc.perform(get("/api/health/db"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"))
                .andExpect(jsonPath("$.error").value("Connection refused"));
    }
}
