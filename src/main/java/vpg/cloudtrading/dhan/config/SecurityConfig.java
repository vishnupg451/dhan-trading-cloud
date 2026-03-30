package vpg.cloudtrading.dhan.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import vpg.cloudtrading.dhan.filter.BasicAuthFilter;

/**
 * Security configuration for the application.
 * Configures HTTP Basic Authentication for admin endpoints.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {
    
    private final BasicAuthFilter basicAuthFilter;
    
    public SecurityConfig(BasicAuthFilter basicAuthFilter) {
        this.basicAuthFilter = basicAuthFilter;
    }

    /**
     * Configure security filter chain.
     * - Public access: /health endpoint
     * - Protected: /api/** endpoints (require Basic Auth)
     *
     * @param http HttpSecurity configuration
     * @return SecurityFilterChain
     * @throws Exception if configuration fails
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .httpBasic(httpBasic -> httpBasic.disable()) // Disable default Basic Auth
            .formLogin(formLogin -> formLogin.disable()) // Disable form login
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/health").permitAll()
                .requestMatchers("/api/**").authenticated()
                .anyRequest().permitAll()
            )
            .addFilterBefore(basicAuthFilter, UsernamePasswordAuthenticationFilter.class);
        
        return http.build();
    }
}
