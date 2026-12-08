package com.hassanelbadawy.stockroom.auth;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hassanelbadawy.stockroom.auth.dto.AuthResponse;
import com.hassanelbadawy.stockroom.auth.dto.LoginRequest;
import com.hassanelbadawy.stockroom.auth.dto.RegisterRequest;
import com.hassanelbadawy.stockroom.auth.dto.UserResponse;
import com.hassanelbadawy.stockroom.common.ConflictException;
import com.hassanelbadawy.stockroom.common.NotFoundException;
import com.hassanelbadawy.stockroom.security.JwtService;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager, JwtService jwtService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = User.normaliseEmail(request.email());
        if (users.existsByEmail(email)) {
            throw new ConflictException("An account with email " + email + " already exists");
        }

        User user = users.save(User.create(email, passwordEncoder.encode(request.password()),
                request.displayName().trim(), Role.STAFF));

        return AuthResponse.bearer(jwtService.issue(user.getEmail(), user.getRole().name()),
                jwtService.ttlSeconds(), UserResponse.from(user));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = User.normaliseEmail(request.email());

        // Throws BadCredentialsException, which the API maps to 401. The message
        // never says whether the email exists, so accounts cannot be enumerated.
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, request.password()));

        User user = users.findByEmail(email)
                .orElseThrow(() -> new NotFoundException("No account for " + email));

        return AuthResponse.bearer(jwtService.issue(user.getEmail(), user.getRole().name()),
                jwtService.ttlSeconds(), UserResponse.from(user));
    }

    @Transactional(readOnly = true)
    public UserResponse currentUser(String email) {
        return users.findByEmail(User.normaliseEmail(email))
                .map(UserResponse::from)
                .orElseThrow(() -> new NotFoundException("No account for " + email));
    }
}
