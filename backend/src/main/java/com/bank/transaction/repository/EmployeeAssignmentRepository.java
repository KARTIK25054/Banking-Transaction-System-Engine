package com.bank.transaction.repository;

import com.bank.transaction.model.EmployeeAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EmployeeAssignmentRepository extends JpaRepository<EmployeeAssignment, Long> {

    Optional<EmployeeAssignment> findByAssignmentRef(String assignmentRef);

    List<EmployeeAssignment> findByBranchIdOrderByCreatedAtDesc(Long branchId);

    List<EmployeeAssignment> findByBranchIdAndEmployeeUsernameOrderByCreatedAtDesc(Long branchId, String employeeUsername);
}
