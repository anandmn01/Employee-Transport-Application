
package com.employee.transport.service;

import com.employee.transport.dto.LoginRequest;
import com.employee.transport.dto.LoginResponse;
import com.employee.transport.entity.UserAccount;
import com.employee.transport.repository.UserAccountRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.employee.transport.dto.CreateAccountRequest;
import com.employee.transport.entity.Employee;
import com.employee.transport.repository.EmployeeRepository;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Service
public class AuthService {

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmployeeRepository employeeRepository;

    public AuthService(
            UserAccountRepository userAccountRepository,
            PasswordEncoder passwordEncoder,
            EmployeeRepository employeeRepository) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.employeeRepository = employeeRepository;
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

    
@Transactional
public LoginResponse createAccount(CreateAccountRequest request) {
    if (!java.util.Set.of("EMPLOYEE", "DRIVER", "ADMIN", "VENDOR")
            .contains(request.getRole())) {
        throw new IllegalArgumentException("Invalid role.");
    }

    Employee employee = employeeRepository.findById(request.getEmployeeId())
            .orElseThrow(() -> new IllegalArgumentException(
                    "Employee not found with ID: " + request.getEmployeeId()));

    if (!employee.isActive()) {
        throw new IllegalArgumentException(
                "Cannot create an account for an inactive employee.");
    }

    if (userAccountRepository
            .findByEmployeeEmployeeCode(employee.getEmployeeCode())
            .isPresent()) {
        throw new IllegalArgumentException(
                "An account already exists for this employee.");
    }

    UserAccount account = new UserAccount();
    account.setEmployee(employee);
    account.setPasswordHash(passwordEncoder.encode(request.getPassword()));
    account.setRole(request.getRole());
    account.setActive(true);

    userAccountRepository.save(account);

    return new LoginResponse(
            employee.getEmployeeCode(),
            employee.getFullName(),
            account.getRole(),
            "Account created successfully");
}

}
