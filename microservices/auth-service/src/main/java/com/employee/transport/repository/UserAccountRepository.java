
package com.employee.transport.repository;

import com.employee.transport.entity.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserAccountRepository
        extends JpaRepository<UserAccount, Long> {

    Optional<UserAccount> findByEmployeeId(Long employeeId);

    boolean existsByRole(String role);
}
