package com.campusconnect.backend;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.List;
import org.springframework.context.annotation.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
class SecurityConfig {
    @Bean org.springframework.security.oauth2.jwt.JwtDecoder googleDecoder() {
        return org.springframework.security.oauth2.jwt.NimbusJwtDecoder
            .withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs").build();
    }
    @Bean SecurityFilterChain chain(HttpSecurity http, Logins logins, Admins admins) throws Exception {
        var bearer = new OncePerRequestFilter() {
            @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain next) throws ServletException, IOException {
                String h = req.getHeader("Authorization");
                if (h != null && h.startsWith("Bearer "))
                    logins.findByAccess(AccountController.hash(h.substring(7))).filter(l -> l.accessExpiry.isAfter(java.time.Instant.now())).map(l -> l.user).filter(u -> !u.suspended).ifPresent(u ->
                        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                            u.email, null, admins.is(u) ? List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
                                : List.of(new SimpleGrantedAuthority("ROLE_" + u.role)))));
                next.doFilter(req, res);
            }
        };
        return http.csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a.requestMatchers("/api/auth/**", "/api/images/**", "/actuator/health", "/ws", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/error", "/", "/index.html", "/assets/**").permitAll().requestMatchers("/api/admin/**").hasRole("ADMIN")
                // admins moderate only: they cannot trade, deliver or chat
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/items/**", "/api/errands/**", "/api/sales/**", "/api/messages/**", "/api/payments/**", "/api/wishlist/**", "/api/runners/**").hasAnyRole("HOSTELLER", "DAY_SCHOLAR")
                .requestMatchers(org.springframework.http.HttpMethod.PUT, "/api/items/**", "/api/errands/**", "/api/sales/**", "/api/messages/**", "/api/payments/**", "/api/wishlist/**", "/api/runners/**").hasAnyRole("HOSTELLER", "DAY_SCHOLAR")
                .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/items/**", "/api/errands/**", "/api/sales/**", "/api/messages/**", "/api/payments/**", "/api/wishlist/**", "/api/runners/**").hasAnyRole("HOSTELLER", "DAY_SCHOLAR").anyRequest().authenticated())
            .exceptionHandling(x -> x.authenticationEntryPoint((req, res, e) -> res.setStatus(401)))
            .addFilterBefore(limiter(), UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(bearer, UsernamePasswordAuthenticationFilter.class)
            .build();
    }
    // Per-address limit on sign-in and code endpoints. In memory, so it assumes one server.
    private static OncePerRequestFilter limiter() {
        var hits = new java.util.concurrent.ConcurrentHashMap<String, Integer>();
        return new OncePerRequestFilter() {
            @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain next) throws ServletException, IOException {
                long minute = System.currentTimeMillis() / 60000;
                if ("POST".equals(req.getMethod()) && req.getRequestURI().startsWith("/api/auth/") && !req.getRequestURI().equals("/api/auth/refresh")) {
                    if (hits.size() > 10000) hits.clear();
                    if (hits.merge(req.getRemoteAddr() + ":" + minute, 1, Integer::sum) > 30) { res.setStatus(429); return; }
                }
                next.doFilter(req, res);
            }
        };
    }
    @Bean PasswordEncoder encoder() { return new BCryptPasswordEncoder(); }
}
