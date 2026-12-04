package com.bank.transaction.repository;

import com.bank.transaction.model.SystemConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SystemConfigurationRepository extends JpaRepository<SystemConfiguration, Long> {
    Optional<SystemConfiguration> findByConfigKey(String configKey);
    List<SystemConfiguration> findByCategoryOrderByConfigKeyAsc(String category);
    List<SystemConfiguration> findAllByOrderByCategoryAscConfigKeyAsc();
}
