package com.school.notice;

import com.school.audit.AuditService;
import com.school.common.exception.NotFoundException;
import com.school.notice.NoticeDtos.NoticeRequest;
import com.school.notice.NoticeDtos.NoticeResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NoticeServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-11-24T06:00:00Z");

    @Mock
    private NoticeRepository noticeRepository;
    @Mock
    private AuditService auditService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private NoticeService noticeService;

    @BeforeEach
    void setUp() {
        noticeService = new NoticeService(
                noticeRepository,
                auditService,
                eventPublisher,
                Clock.fixed(FIXED_NOW, ZoneId.of("Asia/Dhaka"))
        );
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void create_setsClockPublishedAt_auditsAndPublishesEvent() {
        when(noticeRepository.saveAndFlush(any(Notice.class))).thenAnswer(inv -> {
            Notice saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 7L);
            ReflectionTestUtils.setField(saved, "createdBy", "admin");
            return saved;
        });

        NoticeResponse response = noticeService.create(
                new NoticeRequest("  Sports Day  ", "Line 1\nLine 2", NoticeAudience.STUDENTS, true)
        );

        assertThat(response.id()).isEqualTo(7L);
        assertThat(response.title()).isEqualTo("Sports Day");
        assertThat(response.publishedAt()).isEqualTo(FIXED_NOW);
        verify(auditService).record(eq(NoticeService.AUDIT_NOTICE_PUBLISHED), eq("Notice"), eq("7"), any());

        ArgumentCaptor<NoticePublishedEvent> captor = ArgumentCaptor.forClass(NoticePublishedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue()).isEqualTo(new NoticePublishedEvent(7L, "Sports Day", NoticeAudience.STUDENTS));
    }

    @Test
    void getById_hiddenFromCurrentRole_throws404() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("student", "n/a", List.of(new SimpleGrantedAuthority("ROLE_STUDENT")))
        );
        when(noticeRepository.findByIdAndAudienceIn(eq(42L), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> noticeService.getById(42L))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Notice 42 was not found");
    }
}
