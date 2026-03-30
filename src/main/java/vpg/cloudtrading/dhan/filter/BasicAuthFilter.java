package vpg.cloudtrading.dhan.filter;

import java.io.IOException;
import java.util.Base64;
import java.util.Collections;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import vpg.cloudtrading.dhan.service.AdminAuthService;

/**
 * Filter for HTTP Basic Authentication.
 * Validates admin credentials on every request to protected endpoints.
 * Skips authentication for public endpoints like /health.
 */
@Component
public class BasicAuthFilter extends OncePerRequestFilter {
    
    private static final Logger logger = LoggerFactory.getLogger(BasicAuthFilter.class);
    
    private final AdminAuthService authService;
    
    public BasicAuthFilter(AdminAuthService authService) {
        this.authService = authService;
    }
    
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        // Skip filter for public endpoints
        return path.equals("/health");
    }
    
    @Override
    protected void doFilterInternal(HttpServletRequest request, 
                                   HttpServletResponse response, 
                                   FilterChain filterChain) throws ServletException, IOException {
        
        // Extract Basic Auth header
        String authHeader = request.getHeader("Authorization");
        
        if (authHeader == null || !authHeader.startsWith("Basic ")) {
            logger.debug("Missing or invalid Authorization header");
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setHeader("WWW-Authenticate", "Basic realm=\"Admin Access\"");
            return;
        }
        
        try {
            // Decode Base64 credentials
            String base64Credentials = authHeader.substring(6);
            String credentials = new String(Base64.getDecoder().decode(base64Credentials));
            String[] parts = credentials.split(":", 2);
            
            if (parts.length != 2) {
                logger.debug("Invalid credentials format");
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            
            String username = parts[0];
            String password = parts[1];
            
            // Authenticate
            if (!authService.authenticate(username, password)) {
                logger.warn("Authentication failed for user: {}", username);
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            
            logger.debug("Authentication successful for user: {}", username);
            
            // Set Spring Security context
            UsernamePasswordAuthenticationToken authentication = 
                new UsernamePasswordAuthenticationToken(username, password, Collections.emptyList());
            SecurityContextHolder.getContext().setAuthentication(authentication);
            
            // Continue with the request
            filterChain.doFilter(request, response);
            
        } catch (Exception e) {
            logger.error("Error during authentication", e);
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        } finally {
            // Clear security context after request
            SecurityContextHolder.clearContext();
        }
    }
}
