
package com.employee.transport.service;

import com.employee.transport.dto.AdminBootstrapRequest;
import com.employee.transport.dto.EmployeeDetails;
import com.employee.transport.entity.UserAccount;
import com.employee.transport.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Service
@RequiredArgsConstructor
public class AdminBootstrapService {

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmployeeClient employeeClient;

    @Value("${security.bootstrap.secret}")
    private String bootstrapSecret;

    @Value("${security.bootstrap.employee-code}")
    private String adminEmployeeCode;

    @Transactional
    public String bootstrapAdmin(
            String providedSecret,
            AdminBootstrapRequest request) {

        if (providedSecret == null
                || !MessageDigest.isEqual(
                    bootstrapSecret.getBytes(StandardCharsets.UTF_8),
                    providedSecret.getBytes(StandardCharsets.UTF_8))) {

            throw new AccessDeniedException(
                    "Invalid bootstrap credentials.");
        }

        if (userAccountRepository.existsByRole("ADMIN")) {
            throw new IllegalStateException(
                    "An administrator account already exists.");
        }

        EmployeeDetails employee = employeeClient
                .findByEmployeeCode(adminEmployeeCode)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Configured administrator employee was not found."));

        if (!employee.active()) {
            throw new IllegalArgumentException(
                    "Cannot provision an inactive employee.");
        }

        if (userAccountRepository
                .findByEmployeeId(employee.id()).isPresent()) {

            throw new IllegalStateException(
                    "This employee already has an account.");
        }

        UserAccount account = new UserAccount();
        account.setEmployeeId(employee.id());
        account.setPasswordHash(
                passwordEncoder.encode(request.getPassword()));
        account.setRole("ADMIN");
        account.setActive(true);

        userAccountRepository.save(account);

        return "Initial administrator account created successfully.";
    }
}
