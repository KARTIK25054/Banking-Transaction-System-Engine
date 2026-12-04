package com.bank.transaction.service;

import com.bank.transaction.model.*;
import com.bank.transaction.repository.*;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.boot.actuate.health.HealthComponent;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.boot.actuate.health.Status;
import org.springframework.core.env.Environment;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
public class SystemDashboardAndMonitoringService {

    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final UserSessionRepository sessionRepository;
    private final SecurityEventRepository securityEventRepository;
    private final PrivilegedAccessRequestRepository privilegedRequestRepository;
    private final ConfigurationChangeRequestRepository configChangeRequestRepository;
    private final RecoveryRequestRepository recoveryRequestRepository;
    private final SecurityIncidentRepository incidentRepository;
    private final IntegrationConfigurationRepository integrationRepository;
    private final SystemConfigurationRepository configRepository;
    private final SystemAuditLogRepository auditLogRepository;
    private final NotificationOutboxRepository outboxRepository;
    private final TellerProfileRepository tellerProfileRepository;
    private final LoanOfficerProfileRepository loanOfficerProfileRepository;
    private final BranchManagerProfileRepository branchManagerProfileRepository;
    private final RiskAnalystProfileRepository riskAnalystProfileRepository;
    private final MeterRegistry meterRegistry;
    private final HealthEndpoint healthEndpoint;
    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;
    private final Environment environment;

    public SystemDashboardAndMonitoringService(UserRepository userRepository,
                                               BranchRepository branchRepository,
                                               UserSessionRepository sessionRepository,
                                               SecurityEventRepository securityEventRepository,
                                               PrivilegedAccessRequestRepository privilegedRequestRepository,
                                               ConfigurationChangeRequestRepository configChangeRequestRepository,
                                               RecoveryRequestRepository recoveryRequestRepository,
                                               SecurityIncidentRepository incidentRepository,
                                               IntegrationConfigurationRepository integrationRepository,
                                               SystemConfigurationRepository configRepository,
                                               SystemAuditLogRepository auditLogRepository,
                                               NotificationOutboxRepository outboxRepository,
                                               TellerProfileRepository tellerProfileRepository,
                                               LoanOfficerProfileRepository loanOfficerProfileRepository,
                                               BranchManagerProfileRepository branchManagerProfileRepository,
                                               RiskAnalystProfileRepository riskAnalystProfileRepository,
                                               MeterRegistry meterRegistry,
                                               HealthEndpoint healthEndpoint,
                                               DataSource dataSource,
                                               JdbcTemplate jdbcTemplate,
                                               Environment environment) {
        this.userRepository = userRepository;
        this.branchRepository = branchRepository;
        this.sessionRepository = sessionRepository;
        this.securityEventRepository = securityEventRepository;
        this.privilegedRequestRepository = privilegedRequestRepository;
        this.configChangeRequestRepository = configChangeRequestRepository;
        this.recoveryRequestRepository = recoveryRequestRepository;
        this.incidentRepository = incidentRepository;
        this.integrationRepository = integrationRepository;
        this.configRepository = configRepository;
        this.auditLogRepository = auditLogRepository;
        this.outboxRepository = outboxRepository;
        this.tellerProfileRepository = tellerProfileRepository;
        this.loanOfficerProfileRepository = loanOfficerProfileRepository;
        this.branchManagerProfileRepository = branchManagerProfileRepository;
        this.riskAnalystProfileRepository = riskAnalystProfileRepository;
        this.meterRegistry = meterRegistry;
        this.healthEndpoint = healthEndpoint;
        this.dataSource = dataSource;
        this.jdbcTemplate = jdbcTemplate;
        this.environment = environment;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDashboard() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        OffsetDateTime last24h = now.minusHours(24);

        List<User> allUsers = userRepository.findAll();
        long activeUsers = allUsers.stream().filter(u -> u.isEnabled() && "ACTIVE".equalsIgnoreCase(u.getStatus())).count();
        long suspendedUsers = allUsers.stream().filter(u -> "SUSPENDED".equalsIgnoreCase(u.getStatus())).count();
        long inactiveUsers = allUsers.stream().filter(u -> !u.isEnabled() || "INACTIVE".equalsIgnoreCase(u.getStatus())).count();
        long lockedUsers = allUsers.stream().filter(u -> "LOCKED".equalsIgnoreCase(u.getStatus())).count();

        long activeSessions = sessionRepository.countByStatusAndExpiresAtAfter("ACTIVE", now);
        List<SecurityEvent> recentSecEvents = securityEventRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 150)).getContent();
        long failedLogins24h = recentSecEvents.stream()
                .filter(e -> e.getCreatedAt() != null && e.getCreatedAt().isAfter(last24h))
                .filter(e -> "LOGIN_FAILED".equalsIgnoreCase(e.getEventType()) || "ACCOUNT_LOCKED".equalsIgnoreCase(e.getEventType()))
                .count();
        long suspiciousLogins = recentSecEvents.stream()
                .filter(e -> "HIGH".equalsIgnoreCase(e.getSeverity()) || "CRITICAL".equalsIgnoreCase(e.getSeverity())
                        || "BLOCKED".equalsIgnoreCase(e.getOutcome()))
                .count();

        long pendingPrivileged = privilegedRequestRepository.countByStatus("PENDING_APPROVAL");
        long pendingConfig = configChangeRequestRepository.countByStatus("PENDING_APPROVAL");
        long pendingRecovery = recoveryRequestRepository.countByStatus("PENDING_APPROVAL");
        long pendingAccessRequests = pendingPrivileged + pendingConfig + pendingRecovery;
        long openIncidents = incidentRepository.countByStatusIn(List.of("OPEN", "INVESTIGATING", "CONTAINED"));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("environment", resolveEnvironmentLabel());
        out.put("generatedAt", now);

        // 8 Mandatory Summary Cards
        out.put("totalRegisteredUsers", allUsers.size());
        out.put("activeUsers", activeUsers);
        out.put("suspendedUsers", suspendedUsers);
        out.put("inactiveUsers", inactiveUsers);
        out.put("lockedUsers", lockedUsers);
        out.put("totalBranches", branchRepository.count());
        out.put("activeSystemSessions", activeSessions);
        out.put("failedLoginAttempts", failedLogins24h);
        out.put("pendingAccessRequests", pendingAccessRequests);
        out.put("securityAlerts", openIncidents + suspiciousLogins);

        out.put("healthOverview", buildHealthOverview());
        out.put("infrastructureMetrics", collectRealInfrastructureMetrics());

        // Charts (Real Data Only)
        out.put("userRegistrationsChart", buildUserRegistrationsByMonth(allUsers));
        out.put("activeVsInactiveChart", List.of(
                Map.of("status", "ACTIVE", "count", activeUsers),
                Map.of("status", "INACTIVE", "count", inactiveUsers),
                Map.of("status", "SUSPENDED", "count", suspendedUsers),
                Map.of("status", "LOCKED", "count", lockedUsers)
        ));
        out.put("loginActivityChart", buildLoginActivityByDay(recentSecEvents));
        out.put("userDistributionByRoleChart", buildRoleDistribution(allUsers));
        out.put("employeeDistributionByBranchChart", buildEmployeeBranchDistribution());

        // Security Overview
        out.put("securityOverview", Map.of(
                "failedAuth24h", failedLogins24h,
                "suspiciousActivities", suspiciousLogins,
                "lockedAccounts", lockedUsers,
                "activeSessions", activeSessions,
                "openIncidents", openIncidents
        ));

        // Recent Activity & Pending Administrative Tasks
        out.put("recentSystemActivity", auditLogRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 12))
                .getContent().stream().map(a -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("eventId", a.getAuditId());
                    m.put("actor", a.getActorUsername());
                    m.put("actorRole", a.getActorRole());
                    m.put("eventType", a.getActionType());
                    m.put("module", a.getModule());
                    m.put("description", a.getResourceType() + (a.getResourceId() != null ? ":" + a.getResourceId() : "")
                            + (a.getReason() != null ? " — " + a.getReason() : ""));
                    m.put("ipAddress", a.getIpAddress());
                    m.put("status", a.getOutcome());
                    m.put("severity", a.getSeverity());
                    m.put("createdAt", a.getCreatedAt());
                    return m;
                }).collect(Collectors.toList()));

        List<NotificationOutbox> allOutbox = outboxRepository.findAll();
        long failedJobs = allOutbox.stream().filter(o -> o.getStatus() == OutboxStatus.FAILED).count();
        long pendingUsers = allUsers.stream().filter(u -> "PENDING".equalsIgnoreCase(u.getVerificationStatus())).count();
        out.put("pendingTasks", Map.of(
                "pendingUserVerifications", pendingUsers,
                "pendingAccessRequests", pendingPrivileged,
                "pendingConfigApprovals", pendingConfig,
                "pendingRecoveryApprovals", pendingRecovery,
                "openSecurityIncidents", openIncidents,
                "failedBackgroundJobs", failedJobs
        ));

        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> buildHealthOverview() {
        HealthComponent overall = healthEndpoint.health();
        String backendStatus = overall.getStatus() == Status.UP ? "Operational"
                : overall.getStatus() == Status.OUT_OF_SERVICE ? "Unavailable" : "Degraded";

        String dbStatus = "Unavailable";
        String dbVersion = "Unknown";
        try (Connection c = dataSource.getConnection()) {
            dbVersion = c.getMetaData().getDatabaseProductName() + " " + c.getMetaData().getDatabaseProductVersion();
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            dbStatus = "Operational";
        } catch (Exception ignored) {
            dbStatus = "Unavailable";
        }

        List<NotificationOutbox> outboxAll = outboxRepository.findAll();
        long failedOutbox = outboxAll.stream().filter(o -> o.getStatus() == OutboxStatus.FAILED).count();
        long pendingOutbox = outboxAll.stream().filter(o -> o.getStatus() == OutboxStatus.PENDING).count();
        String jobStatus = failedOutbox > 10 ? "Degraded" : "Operational";

        List<IntegrationConfiguration> integrations = integrationRepository.findAllByOrderByIntegrationCodeAsc();
        long degradedIntegrations = integrations.stream()
                .filter(IntegrationConfiguration::isEnabled)
                .filter(i -> "DEGRADED".equalsIgnoreCase(i.getHealthStatus()) || "UNAVAILABLE".equalsIgnoreCase(i.getHealthStatus()))
                .count();
        String extStatus = integrations.stream().noneMatch(IntegrationConfiguration::isEnabled) ? "Unknown"
                : degradedIntegrations > 0 ? "Degraded" : "Operational";

        Map<String, Object> health = new LinkedHashMap<>();
        health.put("backendApi", backendStatus);
        health.put("frontendAvailability", "Operational");
        health.put("databaseConnectivity", dbStatus);
        health.put("databaseVersion", dbVersion);
        health.put("authenticationService", "Operational");
        health.put("notificationService", pendingOutbox > 100 ? "Degraded" : "Operational");
        health.put("backgroundJobs", jobStatus);
        health.put("backgroundJobsPending", pendingOutbox);
        health.put("backgroundJobsFailed", failedOutbox);
        health.put("externalIntegrations", extStatus);
        health.put("lastCheckedAt", OffsetDateTime.now(ZoneOffset.UTC));
        return health;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> collectRealInfrastructureMetrics() {
        Map<String, Object> m = new LinkedHashMap<>();

        Gauge processCpu = meterRegistry.find("process.cpu.usage").gauge();
        Gauge sysCpu = meterRegistry.find("system.cpu.usage").gauge();
        Gauge jvmUsed = meterRegistry.find("jvm.memory.used").gauge();
        Gauge jvmMax = meterRegistry.find("jvm.memory.max").gauge();
        Gauge uptime = meterRegistry.find("process.uptime").gauge();
        Gauge diskTotal = meterRegistry.find("disk.total").gauge();
        Gauge diskFree = meterRegistry.find("disk.free").gauge();

        m.put("cpuProcessPct", processCpu != null && processCpu.value() >= 0 ? Math.round(processCpu.value() * 1000.0) / 10.0 : null);
        m.put("cpuSystemPct", sysCpu != null && sysCpu.value() >= 0 ? Math.round(sysCpu.value() * 1000.0) / 10.0 : null);
        double usedMb = jvmUsed != null ? jvmUsed.value() / (1024.0 * 1024.0) : -1;
        double maxMb = jvmMax != null && jvmMax.value() > 0 ? jvmMax.value() / (1024.0 * 1024.0) : -1;
        m.put("memoryUsedMb", usedMb >= 0 ? Math.round(usedMb * 10.0) / 10.0 : null);
        m.put("memoryMaxMb", maxMb > 0 ? Math.round(maxMb * 10.0) / 10.0 : null);
        m.put("memoryUsagePct", usedMb >= 0 && maxMb > 0 ? Math.round((usedMb / maxMb) * 1000.0) / 10.0 : null);
        m.put("uptimeSeconds", uptime != null ? Math.round(uptime.value()) : null);

        if (diskTotal != null && diskFree != null && diskTotal.value() > 0) {
            double totalGb = diskTotal.value() / (1024.0 * 1024.0 * 1024.0);
            double freeGb = diskFree.value() / (1024.0 * 1024.0 * 1024.0);
            m.put("diskTotalGb", Math.round(totalGb * 10.0) / 10.0);
            m.put("diskFreeGb", Math.round(freeGb * 10.0) / 10.0);
            m.put("diskUsedPct", Math.round(((totalGb - freeGb) / totalGb) * 1000.0) / 10.0);
        } else {
            m.put("diskTotalGb", null);
            m.put("diskFreeGb", null);
            m.put("diskUsedPct", null);
        }

        long reqCount = 0;
        double totalTimeMs = 0;
        long error5xxCount = 0;
        for (Timer timer : meterRegistry.find("http.server.requests").timers()) {
            long c = timer.count();
            reqCount += c;
            totalTimeMs += timer.totalTime(TimeUnit.MILLISECONDS);
            String st = timer.getId().getTag("status");
            if (st != null && st.startsWith("5")) {
                error5xxCount += c;
            }
        }
        m.put("httpTotalRequests", reqCount);
        m.put("avgApiResponseMs", reqCount > 0 ? Math.round((totalTimeMs / reqCount) * 100.0) / 100.0 : 0.0);
        m.put("httpError5xxCount", error5xxCount);
        m.put("errorRatePct", reqCount > 0 ? Math.round(((double) error5xxCount / reqCount) * 10000.0) / 100.0 : 0.0);

        if (dataSource instanceof HikariDataSource hikari && hikari.getHikariPoolMXBean() != null) {
            HikariPoolMXBean pool = hikari.getHikariPoolMXBean();
            m.put("dbActiveConnections", pool.getActiveConnections());
            m.put("dbIdleConnections", pool.getIdleConnections());
            m.put("dbTotalConnections", pool.getTotalConnections());
            m.put("dbMaxPoolSize", hikari.getMaximumPoolSize());
        } else {
            m.put("dbActiveConnections", null);
            m.put("dbIdleConnections", null);
            m.put("dbTotalConnections", null);
            m.put("dbMaxPoolSize", null);
        }

        m.put("prometheusEndpoint", "/actuator/prometheus");
        m.put("externalGrafanaConfigured", false);
        return m;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getMonitoringSnapshot() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("environment", resolveEnvironmentLabel());
        out.put("health", buildHealthOverview());
        out.put("metrics", collectRealInfrastructureMetrics());
        out.put("outboxRecent", outboxRepository.findAll().stream()
                .sorted(Comparator.comparing(NotificationOutbox::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(20)
                .map(o -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", o.getId());
                    row.put("eventType", o.getEventType());
                    row.put("status", o.getStatus().name());
                    row.put("retryCount", o.getRetryCount());
                    row.put("createdAt", o.getCreatedAt());
                    row.put("processedAt", o.getProcessedAt());
                    return row;
                }).collect(Collectors.toList()));
        out.put("recentSecurityAndErrorEvents", securityEventRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 25))
                .getContent().stream().map(se -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("eventId", se.getEventId());
                    m.put("username", se.getUsername());
                    m.put("eventType", se.getEventType());
                    m.put("severity", se.getSeverity());
                    m.put("outcome", se.getOutcome());
                    m.put("details", se.getDetails());
                    m.put("createdAt", se.getCreatedAt());
                    return m;
                }).collect(Collectors.toList()));
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> generateReport(String reportType) {
        String type = reportType != null ? reportType.toUpperCase() : "SYSTEM_USAGE";
        Map<String, Object> dash = getDashboard();
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("reportType", type);
        report.put("environment", dash.get("environment"));
        report.put("generatedAt", dash.get("generatedAt"));
        report.put("summary", Map.of(
                "totalRegisteredUsers", dash.get("totalRegisteredUsers"),
                "activeUsers", dash.get("activeUsers"),
                "suspendedUsers", dash.get("suspendedUsers"),
                "totalBranches", dash.get("totalBranches"),
                "activeSystemSessions", dash.get("activeSystemSessions"),
                "failedLoginAttempts", dash.get("failedLoginAttempts"),
                "securityAlerts", dash.get("securityAlerts"),
                "pendingAccessRequests", dash.get("pendingAccessRequests")
        ));
        report.put("health", dash.get("healthOverview"));
        report.put("infrastructure", dash.get("infrastructureMetrics"));
        report.put("roleBreakdown", dash.get("userDistributionByRoleChart"));
        report.put("branchBreakdown", dash.get("employeeDistributionByBranchChart"));
        return report;
    }

    public String resolveEnvironmentLabel() {
        Optional<SystemConfiguration> cfg = configRepository.findByConfigKey("app.environment");
        if (cfg.isPresent()) return cfg.get().getCurrentValue();
        String[] profiles = environment.getActiveProfiles();
        if (profiles.length > 0) return profiles[0].toUpperCase();
        return "DEVELOPMENT";
    }

    private List<Map<String, Object>> buildUserRegistrationsByMonth(List<User> users) {
        Map<String, Long> grouped = new TreeMap<>();
        for (User u : users) {
            if (u.getCreatedAt() == null) continue;
            grouped.merge(u.getCreatedAt().atZoneSameInstant(ZoneOffset.UTC).format(MONTH_FMT), 1L, Long::sum);
        }
        return grouped.entrySet().stream()
                .map(e -> Map.<String, Object>of("month", e.getKey(), "registrations", e.getValue()))
                .collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildLoginActivityByDay(List<SecurityEvent> events) {
        Map<String, long[]> byDay = new TreeMap<>();
        for (SecurityEvent se : events) {
            if (se.getCreatedAt() == null) continue;
            String d = se.getCreatedAt().atZoneSameInstant(ZoneOffset.UTC).format(DAY_FMT);
            byDay.computeIfAbsent(d, k -> new long[2]);
            if ("LOGIN_SUCCESS".equalsIgnoreCase(se.getEventType())) byDay.get(d)[0]++;
            else if ("LOGIN_FAILED".equalsIgnoreCase(se.getEventType()) || "ACCOUNT_LOCKED".equalsIgnoreCase(se.getEventType())) {
                byDay.get(d)[1]++;
            }
        }
        return byDay.entrySet().stream()
                .map(e -> Map.<String, Object>of("date", e.getKey(), "successLogins", e.getValue()[0], "failedLogins", e.getValue()[1]))
                .collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildRoleDistribution(List<User> users) {
        Map<String, Long> counts = new TreeMap<>();
        for (User u : users) {
            for (Role r : u.getRoles()) {
                counts.merge(r.getName(), 1L, Long::sum);
            }
        }
        return counts.entrySet().stream()
                .map(e -> Map.<String, Object>of("role", e.getKey(), "count", e.getValue()))
                .collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildEmployeeBranchDistribution() {
        Map<String, Long> counts = new TreeMap<>();
        tellerProfileRepository.findAll().forEach(t -> {
            if (t.getBranch() != null) counts.merge(t.getBranch().getBranchCode(), 1L, Long::sum);
        });
        loanOfficerProfileRepository.findAll().forEach(l -> {
            if (l.getBranch() != null) counts.merge(l.getBranch().getBranchCode(), 1L, Long::sum);
        });
        branchManagerProfileRepository.findAll().forEach(b -> {
            if (b.getBranch() != null) counts.merge(b.getBranch().getBranchCode(), 1L, Long::sum);
        });
        riskAnalystProfileRepository.findAll().forEach(r -> {
            if (r.getBranch() != null) counts.merge(r.getBranch().getBranchCode(), 1L, Long::sum);
        });
        return counts.entrySet().stream()
                .map(e -> Map.<String, Object>of("branchCode", e.getKey(), "employees", e.getValue()))
                .collect(Collectors.toList());
    }
}
