package vpg.cloudtrading.dhan.service;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import vpg.cloudtrading.dhan.client.DhanApiClient;
import vpg.cloudtrading.dhan.context.AccountContext;
import vpg.cloudtrading.dhan.model.ClientConfig;
import vpg.cloudtrading.dhan.model.IpFlag;
import vpg.cloudtrading.dhan.model.IpRegistrationResponse;
import vpg.cloudtrading.dhan.model.RegisteredIpInfo;
import vpg.cloudtrading.dhan.util.NetworkUtils;

/**
 * Service for managing IP whitelisting with Dhan API.
 * 
 * Handles registration and modification of static IP addresses (IPv4 or IPv6)
 * that are whitelisted for API access.
 */
@Service
public class IpWhitelistService {
    
    private static final Logger logger = LoggerFactory.getLogger(IpWhitelistService.class);
    
    private final DhanApiClient dhanApiClient;
    private final ClientRegistryService clientRegistryService;
    
    public IpWhitelistService(DhanApiClient dhanApiClient, ClientRegistryService clientRegistryService) {
        this.dhanApiClient = dhanApiClient;
        this.clientRegistryService = clientRegistryService;
    }
    
    /**
     * Whitelist the current EC2 instance's IPv6 address for a client.
     * 
     * Retrieves the instance's IPv6 address and registers it with Dhan API.
     * 
     * @param clientId the Dhan client ID
     * @param ipFlag PRIMARY or SECONDARY
     * @return the IP registration response
     * @throws IllegalStateException if IPv6 address cannot be determined
     */
    public IpRegistrationResponse whitelistInstanceIpv6(String clientId, IpFlag ipFlag) {
        logger.info("Whitelisting IPv6 for client {} (flag: {})", clientId, ipFlag);
        
        // Get the instance's IPv6 address
        Optional<String> ipv6 = NetworkUtils.getInstanceIpv6Address();
        
        if (ipv6.isEmpty()) {
            throw new IllegalStateException("Could not determine instance IPv6 address");
        }
        
        String ipAddress = ipv6.get();
        logger.info("Instance IPv6 address: {}", ipAddress);
        
        // Set account context for authentication
        ClientConfig clientConfig = clientRegistryService.getClient(clientId);
        if (clientConfig == null) {
            throw new IllegalArgumentException("Client not found: " + clientId);
        }
        
        try {
            AccountContext.setCurrentContext(clientId, clientConfig.getAccessToken());
            
            // Call Dhan API to whitelist the IP
            IpRegistrationResponse response = dhanApiClient.setStaticIp(clientId, ipAddress, ipFlag);
            
            logger.info("Successfully whitelisted IPv6 {} for client {}", ipAddress, clientId);
            return response;
        } finally {
            AccountContext.clearContext();
        }
    }
    
    /**
     * Whitelist a specific IP address for a client.
     * 
     * @param clientId the Dhan client ID
     * @param ipAddress the IP address to whitelist (IPv4 or IPv6)
     * @param ipFlag PRIMARY or SECONDARY
     * @return the IP registration response
     */
    public IpRegistrationResponse whitelistIpAddress(String clientId, String ipAddress, IpFlag ipFlag) {
        logger.info("Whitelisting IP {} for client {} (flag: {})", ipAddress, clientId, ipFlag);
        
        // Set account context for authentication
        ClientConfig clientConfig = clientRegistryService.getClient(clientId);
        if (clientConfig == null) {
            throw new IllegalArgumentException("Client not found: " + clientId);
        }
        
        try {
            AccountContext.setCurrentContext(clientId, clientConfig.getAccessToken());
            
            // Call Dhan API to whitelist the IP
            IpRegistrationResponse response = dhanApiClient.setStaticIp(clientId, ipAddress, ipFlag);
            
            logger.info("Successfully whitelisted IP {} for client {}", ipAddress, clientId);
            return response;
        } finally {
            AccountContext.clearContext();
        }
    }
    
    /**
     * Modify an existing whitelisted IP address for a client.
     * 
     * Can only be used after 7 days from last modification.
     * 
     * @param clientId the Dhan client ID
     * @param ipAddress the new IP address (IPv4 or IPv6)
     * @param ipFlag PRIMARY or SECONDARY
     * @return the IP modification response
     */
    public IpRegistrationResponse modifyWhitelistedIp(String clientId, String ipAddress, IpFlag ipFlag) {
        logger.info("Modifying whitelisted IP to {} for client {} (flag: {})", ipAddress, clientId, ipFlag);
        
        // Set account context for authentication
        ClientConfig clientConfig = clientRegistryService.getClient(clientId);
        if (clientConfig == null) {
            throw new IllegalArgumentException("Client not found: " + clientId);
        }
        
        try {
            AccountContext.setCurrentContext(clientId, clientConfig.getAccessToken());
            
            // Call Dhan API to modify the IP
            IpRegistrationResponse response = dhanApiClient.modifyStaticIp(clientId, ipAddress, ipFlag);
            
            logger.info("Successfully modified whitelisted IP to {} for client {}", ipAddress, clientId);
            return response;
        } finally {
            AccountContext.clearContext();
        }
    }
    
    /**
     * Get currently registered IP addresses for a client.
     * 
     * @param clientId the Dhan client ID
     * @return the registered IP information
     */
    public RegisteredIpInfo getRegisteredIps(String clientId) {
        logger.info("Retrieving registered IPs for client {}", clientId);
        
        // Set account context for authentication
        ClientConfig clientConfig = clientRegistryService.getClient(clientId);
        if (clientConfig == null) {
            throw new IllegalArgumentException("Client not found: " + clientId);
        }
        
        try {
            AccountContext.setCurrentContext(clientId, clientConfig.getAccessToken());
            
            // Call Dhan API to get registered IPs
            RegisteredIpInfo ipInfo = dhanApiClient.getRegisteredIps(clientId);
            
            logger.info("Retrieved registered IPs for client {}: primary={}, secondary={}", 
                clientId, ipInfo.getPrimaryIP(), ipInfo.getSecondaryIP());
            return ipInfo;
        } finally {
            AccountContext.clearContext();
        }
    }
}
