package com.bank.transaction.repository;

import com.bank.transaction.model.Role;
import com.bank.transaction.model.RoleName;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RoleRepository extends JpaRepository<Role, Long> {
    Optional<Role> findByName(String name);

    default Optional<Role> findByName(RoleName name) {
        return name == null ? Optional.empty() : findByName(name.name());
    }

    List<Role> findAllByOrderByHierarchyLevelDescNameAsc();
}
