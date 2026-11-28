package org.example.filestorage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
class SecurityConfig {
    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);
    private static final String LOGIN_TIME = SecurityConfig.class.getName() + ".loginTime";

    @Bean
    AuthenticationProvider credentialsProvider(@Value("${app.credentials-file}") String credentialFile) {
        return new AuthenticationProvider() {
            @Override
            public Authentication authenticate(Authentication authentication) {
                Map<String, String> values = new HashMap<>();
                try {
                    for (String line : Files.readAllLines(Path.of(credentialFile), StandardCharsets.UTF_8)) {
                        int colon = line.indexOf(':');
                        if (colon > 0) {
                            String key = line.substring(0, colon).trim();
                            if (values.putIfAbsent(key, line.substring(colon + 1).trim()) != null) {
                                throw new IOException("Duplicate credential key: " + key);
                            }
                        }
                    }
                    if (values.size() != 2 || !values.containsKey("username") || !values.containsKey("password")
                            || values.get("username").isBlank() || values.get("password").isBlank()) {
                        throw new IOException("Credentials file must contain nonempty username and password entries");
                    }
                } catch (IOException e) {
                    log.error("Cannot read valid login credentials from {}", credentialFile, e);
                    throw new AuthenticationServiceException("Login configuration is unavailable", e);
                }
                String supplied = authentication.getCredentials() == null ? "" : authentication.getCredentials().toString();
                boolean validUser = MessageDigest.isEqual(values.get("username").getBytes(StandardCharsets.UTF_8),
                        authentication.getName().getBytes(StandardCharsets.UTF_8));
                boolean validPassword = MessageDigest.isEqual(values.get("password").getBytes(StandardCharsets.UTF_8),
                        supplied.getBytes(StandardCharsets.UTF_8));
                if (!validUser || !validPassword) {
                    throw new BadCredentialsException("Invalid username or password");
                }
                return UsernamePasswordAuthenticationToken.authenticated(authentication.getName(), null,
                        AuthorityUtils.createAuthorityList("ROLE_USER"));
            }

            @Override
            public boolean supports(Class<?> type) {
                return UsernamePasswordAuthenticationToken.class.isAssignableFrom(type);
            }
        };
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, AuthenticationProvider provider) throws Exception {
        http.authenticationProvider(provider)
            .authorizeHttpRequests(auth -> auth.requestMatchers("/login", "/error", "/style.css").permitAll().anyRequest().authenticated())
            .formLogin(login -> login.loginPage("/login").successHandler((request, response, authentication) -> {
                request.getSession().setAttribute(LOGIN_TIME, Instant.now());
                response.sendRedirect(request.getContextPath() + "/");
            }).permitAll())
            .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
            .addFilterBefore(new AbsoluteSessionTimeoutFilter(), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    static class AbsoluteSessionTimeoutFilter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            HttpSession session = request.getSession(false);
            if (session != null) {
                Object value = session.getAttribute(LOGIN_TIME);
                if (value instanceof Instant loginTime && !Instant.now().isBefore(loginTime.plus(Duration.ofMinutes(15)))) {
                    session.invalidate();
                    org.springframework.security.core.context.SecurityContextHolder.clearContext();
                    response.sendRedirect(request.getContextPath() + "/login?expired");
                    return;
                }
            }
            chain.doFilter(request, response);
        }
    }
}
