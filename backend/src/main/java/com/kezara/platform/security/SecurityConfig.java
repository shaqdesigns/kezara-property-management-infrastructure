package com.kezara.platform.security;

import com.kezara.platform.config.AppProperties;
import com.kezara.platform.repo.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Stateless API: no cookies, no sessions, so CSRF protection is not applicable here (the Node.js frontend
 * has its own CSRF protection for the forms visitors actually submit). CORS is left off on purpose:
 * browsers never call this API directly.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwt, UserRepository users,
                                            AppProperties props) throws Exception {
        ApiKeyChecker keys = new ApiKeyChecker(props.security().publicApiKey());

        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                JsonErrors.write(res, 401, "Unauthorized", "Sign in required"))
                        .accessDeniedHandler((req, res, ex) ->
                                JsonErrors.write(res, 403, "Forbidden", "You do not have permission to do that")))
                .authorizeHttpRequests(a -> a
                        // Public: the X-Public-Key requirement is enforced by PublicKeyFilter.
                        .requestMatchers("/api/v1/public/**", "/api/v1/auth/login",
                                "/api/v1/auth/set-password", "/api/v1/auth/forgot-password").permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        // Any signed-in user (ADMIN, STAFF, LANDLORD, TENANT)
                        .requestMatchers("/api/v1/auth/me", "/api/v1/auth/change-password", "/api/v1/me/**", "/api/v1/requests/*/attachments/**").authenticated()
                        // Landlords & Tenants
                        .requestMatchers("/api/v1/landlord/**").hasRole("LANDLORD")
                        .requestMatchers("/api/v1/tenant/**").hasRole("TENANT")
                        // Staff
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/users").hasRole("ADMIN")
                        .requestMatchers("/api/v1/admin/**").hasAnyRole("ADMIN", "STAFF")
                        // Anything not listed above is closed.
                        .anyRequest().denyAll())
                .addFilterBefore(new RateLimitFilter(keys), UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(new PublicKeyFilter(keys), RateLimitFilter.class)
                .addFilterAfter(new JwtAuthFilter(jwt, users), PublicKeyFilter.class);

        return http.build();
    }
}
