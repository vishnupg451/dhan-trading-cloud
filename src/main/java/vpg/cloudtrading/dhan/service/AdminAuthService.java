package vpg.cloudtrading.dhan.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.GetParameterRequest;
import software.amazon.awssdk.services.ssm.model.ParameterType;
import software.amazon.awssdk.services.ssm.model.PutParameterRequest;
import vpg.cloudtrading.dhan.config.ParameterStoreProperties;

/**
 * Service for admin authentication using AWS Parameter Store.
 * Implements simple HTTP Basic Auth with username/password stored in Parameter Store.
 */
@Service
public class AdminAuthService {
    
    private static final Logger logger = LoggerFactory.getLogger(AdminAuthService.class);
    
    private final SsmClient ssmClient;
    private final ParameterStoreProperties parameterStoreProperties;
    
    public AdminAuthService(SsmClient ssmClient, ParameterStoreProperties parameterStoreProperties) {
        this.ssmClient = ssmClient;
        this.parameterStoreProperties = parameterStoreProperties;
    }
    
    /**
     * Authenticate admin user with username and password.
     * 
     * @param username the username to authenticate
     * @param password the password to authenticate
     * @return true if authentication successful, false otherwise
     */
    public boolean authenticate(String username, String password) {
        try {
            String storedUsername = getParameter("username");
            String storedPassword = getParameter("password");
            
            return username.equals(storedUsername) && password.equals(storedPassword);
        } catch (Exception e) {
            logger.error("Authentication failed due to error", e);
            return false;
        }
    }
    
    /**
     * Change the admin password.
     * 
     * @param newPassword the new password to set
     */
    public void changePassword(String newPassword) {
        putParameter("password", newPassword, ParameterType.SECURE_STRING);
        logger.info("Admin password changed successfully");
    }
    
    /**
     * Get a parameter from Parameter Store.
     * 
     * @param key the parameter key (relative to admin prefix)
     * @return the parameter value
     */
    private String getParameter(String key) {
        GetParameterRequest request = GetParameterRequest.builder()
            .name(parameterStoreProperties.getPrefix() + "/admin/" + key)
            .withDecryption(true)
            .build();
        return ssmClient.getParameter(request).parameter().value();
    }
    
    /**
     * Put a parameter to Parameter Store.
     * 
     * @param key the parameter key (relative to admin prefix)
     * @param value the parameter value
     * @param type the parameter type
     */
    private void putParameter(String key, String value, ParameterType type) {
        PutParameterRequest request = PutParameterRequest.builder()
            .name(parameterStoreProperties.getPrefix() + "/admin/" + key)
            .value(value)
            .type(type)
            .overwrite(true)
            .build();
        ssmClient.putParameter(request);
    }
}
