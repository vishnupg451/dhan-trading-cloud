package vpg.cloudtrading.dhan;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Main Spring Boot application class for Dhan Trading Cloud.
 * Multi-tenant trading application integrating with Dhan API.
 */
@SpringBootApplication(exclude = {UserDetailsServiceAutoConfiguration.class})
@EnableScheduling
public class TradingCloudApplication {

    public static void main(String[] args) {
        SpringApplication.run(TradingCloudApplication.class, args);
    }
}
