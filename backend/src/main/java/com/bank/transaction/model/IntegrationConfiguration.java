package com.bank.transaction.model;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "integration_configurations")
public class IntegrationConfiguration {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "integration_code", nullable = false, unique = true, length = 64)
    private String integrationCode;

    @Column(name = "service_name", nullable = false, length = 120)
    private String serviceName;

    @Column(name = "integration_type", nullable = false, length = 40)
    private String integrationType;

    @Column(name = "endpoint_url", nullable = false, length = 255)
    private String endpointUrl;

    @Column(name = "auth_mode", nullable = false, length = 40)
    private String authMode = "ENV_SECRET_REF";

    @Column(name = "secret_masked_ref", nullable = false, length = 120)
    private String secretMaskedRef = "ENV:UNSET (****)";

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "health_status", nullable = false, length = 25)
    private String healthStatus = "UNKNOWN";

    @Column(name = "last_checked_at")
    private OffsetDateTime lastCheckedAt;

    @Column(name = "latency_ms")
    private Long latencyMs;

    @Column(name = "failure_count", nullable = false)
    private int failureCount = 0;

    @Column(name = "updated_by", length = 50)
    private String updatedBy;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    @PreUpdate
    public void preUpdate() { this.updatedAt = OffsetDateTime.now(); }

    public Long getId() { return id; }
    public String getIntegrationCode() { return integrationCode; }
    public void setIntegrationCode(String integrationCode) { this.integrationCode = integrationCode; }
    public String getServiceName() { return serviceName; }
    public void setServiceName(String serviceName) { this.serviceName = serviceName; }
    public String getIntegrationType() { return integrationType; }
    public void setIntegrationType(String integrationType) { this.integrationType = integrationType; }
    public String getEndpointUrl() { return endpointUrl; }
    public void setEndpointUrl(String endpointUrl) { this.endpointUrl = endpointUrl; }
    public String getAuthMode() { return authMode; }
    public void setAuthMode(String authMode) { this.authMode = authMode; }
    public String getSecretMaskedRef() { return secretMaskedRef; }
    public void setSecretMaskedRef(String secretMaskedRef) { this.secretMaskedRef = secretMaskedRef; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getHealthStatus() { return healthStatus; }
    public void setHealthStatus(String healthStatus) { this.healthStatus = healthStatus; }
    public OffsetDateTime getLastCheckedAt() { return lastCheckedAt; }
    public void setLastCheckedAt(OffsetDateTime lastCheckedAt) { this.lastCheckedAt = lastCheckedAt; }
    public Long getLatencyMs() { return latencyMs; }
    public void setLatencyMs(Long latencyMs) { this.latencyMs = latencyMs; }
    public int getFailureCount() { return failureCount; }
    public void setFailureCount(int failureCount) { this.failureCount = failureCount; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
