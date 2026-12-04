package com.school.audit;

import com.school.audit.AuditDtos.AuditLogResponse;
import com.school.common.PageResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-11-23T12:00:00Z");

    @Mock
    private AuditLogRepository auditLogRepository;

    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneId.of("Asia/Dhaka"));

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void recordAs_truncatesLongActorAt50AndDetailsAt1000() {
        AuditService service = new AuditService(auditLogRepository, clock);

        service.recordAs("a".repeat(75), "NOTICE_PUBLISHED", "Notice", "1", "d".repeat(1200));

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        assertThat(captor.getValue().getActor()).hasSize(50);
        assertThat(captor.getValue().getDetails()).hasSize(1000);
        assertThat(captor.getValue().getCreatedAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    void search_filtersByActorAndMapsResponse() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", "n/a", List.of())
        );
        AuditService service = new AuditService(auditLogRepository, clock);
        AuditLog log = new AuditLog("admin", "LOGIN_SUCCESS", "AppUser", "1", "Logged in", FIXED_NOW);
        ReflectionTestUtils.setField(log, "id", 10L);
        when(auditLogRepository.findByActorIgnoreCase(any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(log)));

        PageResponse<AuditLogResponse> result = service.search("  ADMIN  ", null, PageRequest.of(0, 25));

        assertThat(result.content()).singleElement().satisfies(item -> {
            assertThat(item.id()).isEqualTo(10L);
            assertThat(item.actor()).isEqualTo("admin");
            assertThat(item.action()).isEqualTo("LOGIN_SUCCESS");
        });
    }
}
