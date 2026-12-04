package com.school;

import com.school.notification.NotificationRepository;
import com.school.security.JwtService;
import com.school.security.SecurityProperties;
import com.school.user.AppUser;
import com.school.user.AppUserRepository;
import com.school.user.Role;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import javax.sql.DataSource;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies prod-profile F34 tuning (lazy init, smaller Hikari pool, excluded auto-configs,
 * lazy Swagger, and BCrypt cost 10 verifying existing cost-12 hashes) still runs every feature cleanly.
 */
@ActiveProfiles({"test", "prod"})
@TestPropertySource(properties = {
        "app.security.bcrypt-cost=10",
        "app.security.jwt.secret=k9M#xP2vL8qR4tW7yN1zC5bF0hJ3dG6sA8eU"
})
class ProdProfileTuningIntegrationTest extends CommittedIntegrationTestBase {

    @Autowired
    private DataSource dataSource;
    @Autowired
    private SecurityProperties securityProperties;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private AppUserRepository appUserRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private JwtService jwtService;

    @Test
    void prodTuning_keepsHikariPoolSmall_verifiesLegacyCost12Hashes_firesEvents_andServesHealthAndSwagger()
            throws Exception {
        assertThat(securityProperties.getBcryptCost()).isEqualTo(10);
        assertThat(dataSource).isInstanceOf(HikariDataSource.class);
        HikariDataSource hikari = (HikariDataSource) dataSource;
        assertThat(hikari.getMaximumPoolSize()).isEqualTo(5);
        assertThat(hikari.getMinimumIdle()).isEqualTo(1);

        // Existing $2a$12$ hashes still authenticate even when active cost is 10
        String legacyCost12Hash = new BCryptPasswordEncoder(12).encode("LegacyPass#12");
        assertThat(legacyCost12Hash).startsWith("$2a$12$");
        assertThat(passwordEncoder.matches("LegacyPass#12", legacyCost12Hash)).isTrue();
        assertThat(passwordEncoder.encode("FreshPass#10")).startsWith("$2a$10$");

        AppUser admin = appUserRepository.save(new AppUser(
                "admin", "admin@school.edu", legacyCost12Hash, "Nasima Akter", Role.ADMIN));
        appUserRepository.save(new AppUser(
                "t-1001", "ayesha@school.edu", passwordEncoder.encode("TeacherPass#1"), "Ayesha Rahman", Role.TEACHER));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "admin",
                                "password", "LegacyPass#12"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        // @TransactionalEventListener (DomainEventNotifier) still fires under lazy-initialization=true
        String adminToken = jwtService.generateAccessToken(admin);
        mockMvc.perform(post("/api/v1/notices")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Prod Event Check",
                                "body", "Verifying lazy-init listener",
                                "audience", "TEACHERS",
                                "pinned", false))))
                .andExpect(status().isCreated());

        assertThat(notificationRepository.findAll())
                .singleElement()
                .satisfies(n -> assertThat(n.getMessage()).isEqualTo("Prod Event Check"));

        // Health readiness and on-demand OpenAPI docs still serve 200
        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").isNotEmpty());
    }
}
