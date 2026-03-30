package vpg.cloudtrading.dhan.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.GetParameterRequest;
import software.amazon.awssdk.services.ssm.model.ParameterNotFoundException;
import software.amazon.awssdk.services.ssm.model.ParameterType;
import software.amazon.awssdk.services.ssm.model.PutParameterRequest;

/**
 * Initial admin setup that runs on application startup.
 * Creates default admin credentials if they don't exist in Parameter Store.
 */
@Component
public class InitialAdminSetup implements CommandLineRunner {
    
    private static final Logger logger = LoggerFactory.getLogger(InitialAdminSetup.class);
    private static final String PREFIX = "/dhan-trading/prod/admin";
    
    private final SsmClient ssmClient;
    
    @Value("${admin.initial.username:admin}")
    private String initialUsername;
    
    @Value("${admin.initial.password:changeme123}")
    private String initialPassword;
    
    public InitialAdminSetup(SsmClient ssmClient) {
        this.ssmClient = ssmClient;
    }
    
    @Override
    public void run(String... args) {
        try {
            // Check if admin username already exists
            GetParameterRequest checkRequest = GetParameterRequest.builder()
                .name(PREFIX + "/username")
                .build();
            
            try {
                ssmClient.getParameter(checkRequest);
                logger.info("Admin user already exists in Parameter Store");
                return;
            } catch (ParameterNotFoundException e) {
                // Parameter doesn't exist, create it
                logger.info("Admin user not found, creating initial admin setup");
            }
            
            // Create username parameter
            PutParameterRequest usernameRequest = PutParameterRequest.builder()
                .name(PREFIX + "/username")
                .value(initialUsername)
                .type(ParameterType.STRING)
                .description("Admin username for Basic Auth")
                .build();
            ssmClient.putParameter(usernameRequest);
            logger.info("Created admin username parameter");
            
            // Create password parameter (SecureString for encryption)
            PutParameterRequest passwordRequest = PutParameterRequest.builder()
                .name(PREFIX + "/password")
                .value(initialPassword)
                .type(ParameterType.SECURE_STRING)
                .description("Admin password for Basic Auth (encrypted)")
                .build();
            ssmClient.putParameter(passwordRequest);
            logger.info("Created admin password parameter");
            
            logger.info("Initial admin user created: {}", initialUsername);
            logger.warn("IMPORTANT: Change the default password immediately using the change-password endpoint!");
            
        } catch (Exception e) {
            logger.error("Failed to create initial admin setup", e);
            logger.error("Application may not function correctly without admin credentials");
        }
    }
}
