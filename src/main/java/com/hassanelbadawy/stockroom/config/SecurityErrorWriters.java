package com.hassanelbadawy.stockroom.config;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Security failures happen before the request reaches a controller, so
 * {@code @RestControllerAdvice} never sees them. These two writers keep the
 * error shape the same as the rest of the API (RFC 9457 problem details).
 */
final class SecurityErrorWriters {

    private SecurityErrorWriters() {
    }

    static AuthenticationEntryPoint unauthorized(ObjectMapper mapper) {
        return (request, response, ex) -> write(mapper, request, response, HttpStatus.UNAUTHORIZED,
                "Authentication required", "Provide a valid bearer token in the Authorization header.");
    }

    static AccessDeniedHandler forbidden(ObjectMapper mapper) {
        return (request, response, ex) -> write(mapper, request, response, HttpStatus.FORBIDDEN,
                "Access denied", "This account is not allowed to perform that action.");
    }

    private static void write(ObjectMapper mapper, HttpServletRequest request, HttpServletResponse response,
            HttpStatus status, String title, String detail) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setProperty("path", request.getRequestURI());
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), problem);
    }
}
