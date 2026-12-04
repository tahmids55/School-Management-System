package com.school.user;

import com.school.audit.AuditService;
import com.school.auth.RefreshTokenService;
import com.school.common.exception.BusinessRuleException;
import com.school.user.UserDtos.UserResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-11-25T10:00:00Z");

    @Mock
    private AppUserRepository appUserRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private PasswordGenerator passwordGenerator;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private AuditService auditService;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(
                appUserRepository,
                passwordEncoder,
                passwordGenerator,
                refreshTokenService,
                auditService,
                Clock.fixed(FIXED_NOW, ZoneId.of("Asia/Dhaka"))
        );
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void updateStatus_selfDisableThrows422_andOtherDisableRevokesSessions() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", "n/a", List.of())
        );
        AppUser admin = new AppUser("admin", "admin@school.edu", "$2a$12$h", "Nasima", Role.ADMIN);
        ReflectionTestUtils.setField(admin, "id", 1L);
        when(appUserRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> userService.updateStatus(1L, false))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("You cannot disable your own account");
        verify(refreshTokenService, never()).revokeAllForUser(any());

        AppUser teacher = new AppUser("t-1001", "t@school.edu", "$2a$12$h", "Ayesha", Role.TEACHER);
        ReflectionTestUtils.setField(teacher, "id", 2L);
        when(appUserRepository.findById(2L)).thenReturn(Optional.of(teacher));

        UserResponse disabled = userService.updateStatus(2L, false);
        assertThat(disabled.enabled()).isFalse();
        verify(refreshTokenService).revokeAllForUser(teacher);
        verify(auditService).record(eq(UserService.AUDIT_ACCOUNT_DISABLED), eq("AppUser"), eq("2"), contains("t-1001"));
    }

    @Test
    void unlock_clearsLockTimeAndFailedAttempts_andAudits() {
        AppUser student = new AppUser("s-1", "s@school.edu", "$2a$12$h", "Amina", Role.STUDENT);
        ReflectionTestUtils.setField(student, "id", 3L);
        student.setLockedUntil(FIXED_NOW.plusSeconds(300));
        student.setFailedLoginAttempts(5);
        when(appUserRepository.findById(3L)).thenReturn(Optional.of(student));

        UserResponse unlocked = userService.unlock(3L);

        assertThat(unlocked.locked()).isFalse();
        assertThat(student.getLockedUntil()).isNull();
        assertThat(student.getFailedLoginAttempts()).isZero();
        verify(auditService).record(eq(UserService.AUDIT_ACCOUNT_UNLOCKED), eq("AppUser"), eq("3"), contains("s-1"));
    }
}
