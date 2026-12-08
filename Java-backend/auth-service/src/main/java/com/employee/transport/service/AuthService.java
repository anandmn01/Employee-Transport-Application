package com.employee.transport.service;

import com.employee.transport.dto.CreateAccountRequest;
import com.employee.transport.dto.EmployeeDetails;
import com.employee.transport.dto.LoginRequest;
import com.employee.transport.dto.LoginResponse;
import com.employee.transport.entity.UserAccount;
import com.employee.transport.repository.UserAccountRepository;
import com.employee.transport.security.JwtService;

import lombok.RequiredArgsConstructor;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmployeeClient employeeClient;
    private final JwtService jwtService;

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {

        EmployeeDetails employee = employeeClient
                .findByEmployeeCode(request.getEmployeeCode())
                .orElseThrow(() -> new BadCredentialsException(
                        "Invalid employee ID or password."));

        UserAccount account = userAccountRepository
                .findByEmployeeId(employee.id())
                .orElseThrow(() -> new BadCredentialsException(
                        "Invalid employee ID or password."));

        if (!account.isActive()
                || !employee.active()
                || !passwordEncoder.matches(
                        request.getPassword(),
                        account.getPasswordHash())) {

            throw new BadCredentialsException(
                    "Invalid employee ID or password.");
        }

        String token = jwtService.generateToken(
                employee.employeeCode(),
                account.getRole());

        return new LoginResponse(
                employee.employeeCode(),
                employee.fullName(),
                account.getRole(),
                token,
                "Bearer",
                "Login successful");
    }

    @Transactional(readOnly = true)
    public LoginResponse getCurrentUser(String employeeCode) {
        EmployeeDetails employee = employeeClient
                .findByEmployeeCode(employeeCode)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Employee not found with code: " + employeeCode));

        UserAccount account = userAccountRepository
                .findByEmployeeId(employee.id())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Account not found for employee: " + employeeCode));

        if (!account.isActive() || !employee.active()) {
            throw new IllegalStateException("Account or employee is inactive.");
        }

        return new LoginResponse(
                employee.employeeCode(),
                employee.fullName(),
                account.getRole(),
                null,
                null,
                "Authenticated user profile");
    }

    @Transactional
    public LoginResponse createAccount(CreateAccountRequest request) {

        EmployeeDetails employee = employeeClient
                .findByEmployeeCode(request.getEmployeeCode())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Employee not found with code: "
                                + request.getEmployeeCode()));

        if (!employee.active()) {
            throw new IllegalArgumentException(
                    "Cannot create an account for an inactive employee.");
        }

        if (userAccountRepository.findByEmployeeId(employee.id()).isPresent()) {
            throw new IllegalArgumentException(
                    "An account already exists for this employee.");
        }

        UserAccount account = new UserAccount();
        account.setEmployeeId(employee.id());
        account.setPasswordHash(
                passwordEncoder.encode(request.getPassword()));
        account.setRole("EMPLOYEE");
        account.setActive(true);

        userAccountRepository.save(account);

        return new LoginResponse(
                employee.employeeCode(),
                employee.fullName(),
                account.getRole(),
                null,
                null,
                "Account created successfully");
    }

    @Transactional
    public void resetEmployeePassword(
            String employeeCode,
            String newPassword) {

        EmployeeDetails employee = employeeClient
                .findByEmployeeCode(employeeCode)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Employee not found with code: " + employeeCode));

        UserAccount account = userAccountRepository
                .findByEmployeeId(employee.id())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Account not found for employee: " + employeeCode));

        account.setPasswordHash(passwordEncoder.encode(newPassword));
        userAccountRepository.save(account);
    }

    @Transactional
    public void changePassword(
            String employeeCode,
            String currentPassword,
            String newPassword) {

        EmployeeDetails employee = employeeClient
                .findByEmployeeCode(employeeCode)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Employee not found with code: " + employeeCode));

        UserAccount account = userAccountRepository
                .findByEmployeeId(employee.id())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Account not found for employee: " + employeeCode));

        if (!account.isActive() || !employee.active()) {
            throw new IllegalStateException("Account or employee is inactive.");
        }

        if (!passwordEncoder.matches(currentPassword, account.getPasswordHash())) {
            throw new BadCredentialsException("Current password is incorrect.");
        }

        account.setPasswordHash(passwordEncoder.encode(newPassword));
        userAccountRepository.save(account);
    }
}
