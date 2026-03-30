package vpg.cloudtrading.dhan.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuration properties for AWS Parameter Store paths.
 * Externalized to support different environments (local, dev, prod).
 */
@Component
@ConfigurationProperties(prefix = "aws.parameter-store")
public class ParameterStoreProperties {
    
    private String prefix = "/dhan-trading/local";
    private String clientsListKey;
    
    public String getPrefix() {
        return prefix;
    }
    
    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }
    
    public String getClientsListKey() {
        if (clientsListKey == null) {
            return prefix + "/clients/list";
        }
        return clientsListKey;
    }
    
    public void setClientsListKey(String clientsListKey) {
        this.clientsListKey = clientsListKey;
    }
    
    public String getClientConfigKey(String clientId) {
        return prefix + "/" + clientId + "/config";
    }
}
