package com.bank.transaction.repository;

import com.bank.transaction.model.IntegrationConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface IntegrationConfigurationRepository extends JpaRepository<IntegrationConfiguration, Long> {
    Optional<IntegrationConfiguration> findByIntegrationCode(String integrationCode);
    List<IntegrationConfiguration> findAllByOrderByIntegrationCodeAsc();
}
