package vpg.cloudtrading.dhan.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * Health check endpoint for monitoring application status.
 * This endpoint is used to verify the application is running and responsive.
 */
@RestController
public class HealthController {

    private final LocalDateTime startTime = LocalDateTime.now();

    /**
     * Health check endpoint.
     * Returns basic application status information.
     *
     * @return ResponseEntity with health status
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> health = new HashMap<>();
        health.put("status", "UP");
        health.put("timestamp", LocalDateTime.now());
        health.put("uptime", java.time.Duration.between(startTime, LocalDateTime.now()).toString());
        health.put("application", "Dhan Trading Cloud");
        health.put("version", "1.0-SNAPSHOT");
        
        return ResponseEntity.ok(health);
    }
}
