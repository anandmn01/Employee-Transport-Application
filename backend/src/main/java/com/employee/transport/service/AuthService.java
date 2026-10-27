
package com.employee.transport.service;

import com.employee.transport.dto.LoginRequest;
import com.employee.transport.dto.LoginResponse;
import com.employee.transport.entity.UserAccount;
import com.employee.transport.repository.UserAccountRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(
            UserAccountRepository userAccountRepository,
            PasswordEncoder passwordEncoder) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        UserAccount account = userAccountRepository
                .findByEmployeeEmployeeCode(request.getEmployeeCode())
                .orElseThrow(() -> new BadCredentialsException(
                        "Invalid employee ID or password."));

        if (!account.isActive()
                || !account.getEmployee().isActive()
                || !passwordEncoder.matches(
                        request.getPassword(), account.getPasswordHash())) {
            throw new BadCredentialsException(
                    "Invalid employee ID or password.");
        }

        return new LoginResponse(
                account.getEmployee().getEmployeeCode(),
                account.getEmployee().getFullName(),
                account.getRole(),
                "Login successful");
    }
}
