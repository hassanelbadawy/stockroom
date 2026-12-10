package com.hassanelbadawy.stockroom.auth;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.hassanelbadawy.stockroom.auth.dto.AuthResponse;
import com.hassanelbadawy.stockroom.auth.dto.UserResponse;
import com.hassanelbadawy.stockroom.config.JwtProperties;
import com.hassanelbadawy.stockroom.config.SecurityConfig;
import com.hassanelbadawy.stockroom.security.JwtAuthenticationFilter;
import com.hassanelbadawy.stockroom.security.JwtService;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
@EnableConfigurationProperties(JwtProperties.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private AuthService authService;

    @Test
    void registeringReturns201AndAToken() throws Exception {
        UserResponse user = new UserResponse(1L, "new@stockroom.local", "New Person", Role.STAFF,
                Instant.parse("2026-01-01T10:00:00Z"));
        given(authService.register(any())).willReturn(AuthResponse.bearer("token-value", 3600, user));

        String body = """
                {"email": "new@stockroom.local", "password": "Password123!", "displayName": "New Person"}
                """;

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("token-value"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.role").value("STAFF"));
    }

    @Test
    void rejectsAnInvalidEmail() throws Exception {
        String body = """
                {"email": "not-an-email", "password": "Password123!", "displayName": "New Person"}
                """;

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists());
    }

    @Test
    void rejectsAShortPassword() throws Exception {
        String body = """
                {"email": "new@stockroom.local", "password": "short", "displayName": "New Person"}
                """;

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void loginIsPublic() throws Exception {
        UserResponse user = new UserResponse(1L, "staff@stockroom.local", "Staff", Role.STAFF,
                Instant.parse("2026-01-01T10:00:00Z"));
        given(authService.login(any())).willReturn(AuthResponse.bearer("token-value", 3600, user));

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "staff@stockroom.local", "password": "Password123!"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("token-value"));
    }
}
