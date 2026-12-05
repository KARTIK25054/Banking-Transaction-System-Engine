package com.bank.transaction.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("JwtTokenProvider Unit Tests")
class JwtTokenProviderTest {

    private static final String BASE64_TEST_SECRET = Base64.getEncoder()
            .encodeToString("test-jwt-secret-key-must-be-at-least-256-bits-long-123456".getBytes());

    @Test
    @DisplayName("Should generate valid access token with username, roles, sessionId, and FULL_ACCESS stage")
    void generateAccessTokenWithSession_ValidClaims_ParsesCorrectly() {
        JwtTokenProvider provider = new JwtTokenProvider(BASE64_TEST_SECRET, 600_000L, 1_800_000L, 300_000L);
        String token = provider.generateAccessToken("teller_1", List.of("ROLE_TELLER", "CASH_DEPOSIT"));

        assertTrue(provider.validateToken(token));
        assertEquals("teller_1", provider.getUsernameFromToken(token));
        assertEquals("FULL_ACCESS", provider.getTokenStage(token));
        assertEquals(List.of("ROLE_TELLER", "CASH_DEPOSIT"), provider.getRolesFromToken(token));
        assertNotNull(provider.getSessionIdFromToken(token));
    }

    @Test
    @DisplayName("Should mark pre-auth MFA token with MFA_PENDING stage")
    void generateMfaPendingToken_SetsMfaPendingStage() {
        JwtTokenProvider provider = new JwtTokenProvider(BASE64_TEST_SECRET, 600_000L, 1_800_000L, 300_000L);
        String mfaToken = provider.generateMfaPendingToken("cust_1", "CH-999");

        assertTrue(provider.validateToken(mfaToken));
        assertEquals("cust_1", provider.getUsernameFromToken(mfaToken));
        assertEquals("MFA_PENDING", provider.getTokenStage(mfaToken));
    }

    @Test
    @DisplayName("Should reject tampered, expired, or malformed JWT tokens")
    void validateToken_TamperedExpiredOrMalformed_ReturnsFalse() {
        JwtTokenProvider provider = new JwtTokenProvider(BASE64_TEST_SECRET, 600_000L, 1_800_000L, 300_000L);
        String valid = provider.generateAccessToken("alice", List.of("ROLE_CUSTOMER"));
        String tampered = valid.substring(0, valid.length() - 4) + "XXXX";

        assertFalse(provider.validateToken(tampered));
        assertFalse(provider.validateToken("not.a.jwt"));
        assertFalse(provider.validateToken(""));

        JwtTokenProvider expiredProvider = new JwtTokenProvider(BASE64_TEST_SECRET, -10_000L, -10_000L, -10_000L);
        String expired = expiredProvider.generateAccessToken("alice", List.of("ROLE_CUSTOMER"));
        assertFalse(provider.validateToken(expired));
    }
}
