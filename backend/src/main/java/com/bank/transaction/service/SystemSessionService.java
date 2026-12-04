package com.bank.transaction.service;

import com.bank.transaction.model.User;
import com.bank.transaction.model.UserSession;
import com.bank.transaction.repository.UserRepository;
import com.bank.transaction.repository.UserSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

@Service
public class SystemSessionService {

    private final UserSessionRepository sessionRepository;
    private final UserRepository userRepository;

    public SystemSessionService(UserSessionRepository sessionRepository,
                                UserRepository userRepository) {
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public void registerSession(String sessionId, User user, String ipAddress,
                                String userAgent, String deviceId, long expirationMs) {
        if (sessionId == null || sessionId.isBlank() || user == null) {
            return;
        }
        UserSession session = new UserSession();
        session.setSessionId(sessionId);
        session.setUser(user);
        session.setUsername(user.getUsername());
        session.setIpAddress(ipAddress != null ? ipAddress : "127.0.0.1");
        session.setUserAgent(userAgent != null && userAgent.length() > 250 ? userAgent.substring(0, 250) : userAgent);
        session.setDeviceId(deviceId);
        session.setStatus("ACTIVE");
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        session.setIssuedAt(now);
        session.setLastActivityAt(now);
        session.setExpiresAt(now.plusNanos(Math.max(60_000L, expirationMs) * 1_000_000L));
        sessionRepository.save(session);

        user.setLastLoginAt(now);
        userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public boolean isSessionRevoked(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return false;
        }
        Optional<UserSession> opt = sessionRepository.findBySessionId(sessionId);
        if (opt.isEmpty()) {
            return false;
        }
        UserSession s = opt.get();
        return "REVOKED".equalsIgnoreCase(s.getStatus())
                || ("EXPIRED".equalsIgnoreCase(s.getStatus()))
                || (s.getExpiresAt() != null && s.getExpiresAt().isBefore(OffsetDateTime.now(ZoneOffset.UTC)));
    }
}
