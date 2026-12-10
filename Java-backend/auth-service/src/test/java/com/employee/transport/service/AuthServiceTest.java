package com.employee.transport.service;

import com.employee.transport.dto.EmployeeDetails;
import com.employee.transport.dto.LoginResponse;
import com.employee.transport.entity.UserAccount;
import com.employee.transport.repository.UserAccountRepository;
import com.employee.transport.security.JwtService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private EmployeeClient employeeClient;

    @Mock
    private JwtService jwtService;

    @Mock
    private TokenRevocationService tokenRevocationService;

    @InjectMocks
    private AuthService authService;

    @Test
    void getCurrentUserReturnsAuthenticatedUserInfo() {
        EmployeeDetails employee = new EmployeeDetails(10L, "EMP-10", "Anand", true);
        UserAccount account = new UserAccount();
        account.setEmployeeId(10L);
        account.setRole("EMPLOYEE");
        account.setActive(true);

        when(employeeClient.findByEmployeeCode("EMP-10")).thenReturn(Optional.of(employee));
        when(userAccountRepository.findByEmployeeId(10L)).thenReturn(Optional.of(account));

        LoginResponse response = authService.getCurrentUser("EMP-10");

        assertEquals("EMP-10", response.getEmployeeCode());
        assertEquals("Anand", response.getFullName());
        assertEquals("EMPLOYEE", response.getRole());
        assertNull(response.getAccessToken());
    }

    @Test
    void changePasswordRejectsIncorrectCurrentPassword() {
        EmployeeDetails employee = new EmployeeDetails(10L, "EMP-10", "Anand", true);
        UserAccount account = new UserAccount();
        account.setEmployeeId(10L);
        account.setPasswordHash("hashed");
        account.setActive(true);

        when(employeeClient.findByEmployeeCode("EMP-10")).thenReturn(Optional.of(employee));
        when(userAccountRepository.findByEmployeeId(10L)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        assertThrows(BadCredentialsException.class,
                () -> authService.changePassword("EMP-10", "wrong", "NewPass@123"));
        verify(userAccountRepository, never()).save(any());
    }

    @Test
    void changePasswordEncodesAndSavesWhenCurrentPasswordMatches() {
        EmployeeDetails employee = new EmployeeDetails(10L, "EMP-10", "Anand", true);
        UserAccount account = new UserAccount();
        account.setEmployeeId(10L);
        account.setPasswordHash("old-hash");
        account.setActive(true);

        when(employeeClient.findByEmployeeCode("EMP-10")).thenReturn(Optional.of(employee));
        when(userAccountRepository.findByEmployeeId(10L)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches("OldPass@1", "old-hash")).thenReturn(true);
        when(passwordEncoder.encode("NewPass@123")).thenReturn("new-hash");

        authService.changePassword("EMP-10", "OldPass@1", "NewPass@123");

        assertEquals("new-hash", account.getPasswordHash());
        verify(userAccountRepository).save(account);
        verify(tokenRevocationService).revokeTokensIssuedBeforeNow("EMP-10");
    }
}
