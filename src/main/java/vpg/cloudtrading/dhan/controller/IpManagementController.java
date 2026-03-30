package vpg.cloudtrading.dhan.controller;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vpg.cloudtrading.dhan.model.IpFlag;
import vpg.cloudtrading.dhan.model.IpRegistrationResponse;
import vpg.cloudtrading.dhan.model.RegisteredIpInfo;
import vpg.cloudtrading.dhan.service.IpWhitelistService;
import vpg.cloudtrading.dhan.util.NetworkUtils;

/**
 * Controller for managing IP whitelisting with Dhan API.
 * 
 * Provides endpoints to:
 * - Get instance IPv6 address
 * - Whitelist instance IPv6 for a client
 * - Whitelist specific IP address for a client
 * - Modify whitelisted IP address
 * - Get registered IPs for a client
 * - Verify instance IP registration
 */
@RestController
@RequestMapping("/api/ip")
public class IpManagementController {

    private static final Logger logger = LoggerFactory.getLogger(IpManagementController.class);

    private final IpWhitelistService ipWhitelistService;

    public IpManagementController(IpWhitelistService ipWhitelistService) {
        this.ipWhitelistService = ipWhitelistService;
    }

    /**
     * Get the current EC2 instance's IPv6 address.
     * 
     * @return the IPv6 address
     */
    @GetMapping("/instance-ipv6")
    public ResponseEntity<?> getInstanceIpv6() {
        try {
            Optional<String> ipv6 = NetworkUtils.getInstanceIpv6Address();
            
            if (ipv6.isEmpty()) {
                return ResponseEntity.status(500)
                    .body(Map.of("error", "Could not determine instance IPv6 address"));
            }
            
            return ResponseEntity.ok(Map.of("ipv6", ipv6.get()));
        } catch (Exception e) {
            logger.error("Error getting instance IPv6 address", e);
            return ResponseEntity.status(500)
                .body(Map.of("error", "Failed to get instance IPv6 address: " + e.getMessage()));
        }
    }

    /**
     * Whitelist the current EC2 instance's IPv6 address for a client.
     * 
     * @param clientId the Dhan client ID
     * @param ipFlag PRIMARY or SECONDARY
     * @return the IP registration response
     */
    @PostMapping("/whitelist-instance/{clientId}")
    public ResponseEntity<?> whitelistInstanceIpv6(@PathVariable String clientId, 
                                                    @RequestBody IpFlag ipFlag) {
        try {
            IpRegistrationResponse response = ipWhitelistService.whitelistInstanceIpv6(clientId, ipFlag);
            return ResponseEntity.ok(response);
        } catch (IllegalStateException e) {
            logger.error("Could not determine instance IPv6 address for client {}", clientId, e);
            return ResponseEntity.status(500)
                .body(Map.of("error", e.getMessage()));
        } catch (IllegalArgumentException e) {
            logger.error("Invalid client ID: {}", clientId);
            return ResponseEntity.badRequest()
                .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error whitelisting IPv6 for client {}", clientId, e);
            return ResponseEntity.status(500)
                .body(Map.of("error", "Failed to whitelist IPv6: " + e.getMessage()));
        }
    }

    /**
     * Whitelist a specific IP address for a client.
     * 
     * @param clientId the Dhan client ID
     * @param request the IP whitelist request
     * @return the IP registration response
     */
    @PostMapping("/whitelist/{clientId}")
    public ResponseEntity<?> whitelistIpAddress(@PathVariable String clientId, 
                                                 @RequestBody WhitelistIpAddressRequest request) {
        try {
            IpRegistrationResponse response = ipWhitelistService.whitelistIpAddress(clientId, request.getIpAddress(), request.getIpFlag());
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            logger.error("Invalid client ID: {}", clientId);
            return ResponseEntity.badRequest()
                .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error whitelisting IP {} for client {}", request.getIpAddress(), clientId, e);
            return ResponseEntity.status(500)
                .body(Map.of("error", "Failed to whitelist IP: " + e.getMessage()));
        }
    }

    /**
     * Modify an existing whitelisted IP address for a client.
     * 
     * Can only be used after 7 days from last modification.
     * 
     * @param clientId the Dhan client ID
     * @param request the IP modification request
     * @return the IP modification response
     */
    @PutMapping("/whitelist/{clientId}")
    public ResponseEntity<?> modifyWhitelistedIp(@PathVariable String clientId, 
                                                  @RequestBody WhitelistIpAddressRequest request) {
        try {
            IpRegistrationResponse response = ipWhitelistService.modifyWhitelistedIp(clientId, request.getIpAddress(), request.getIpFlag());
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            logger.error("Invalid client ID: {}", clientId);
            return ResponseEntity.badRequest()
                .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error modifying IP {} for client {}", request.getIpAddress(), clientId, e);
            return ResponseEntity.status(500)
                .body(Map.of("error", "Failed to modify IP: " + e.getMessage()));
        }
    }

    /**
     * Get currently registered IP addresses for a client.
     * 
     * @param clientId the Dhan client ID
     * @return the registered IP information
     */
    @GetMapping("/registered/{clientId}")
    public ResponseEntity<?> getRegisteredIps(@PathVariable String clientId) {
        try {
            RegisteredIpInfo ipInfo = ipWhitelistService.getRegisteredIps(clientId);
            return ResponseEntity.ok(ipInfo);
        } catch (IllegalArgumentException e) {
            logger.error("Invalid client ID: {}", clientId);
            return ResponseEntity.badRequest()
                .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error retrieving registered IPs for client {}", clientId, e);
            return ResponseEntity.status(500)
                .body(Map.of("error", "Failed to retrieve registered IPs: " + e.getMessage()));
        }
    }

    /**
     * Verify if the current EC2 instance's IPv6 address is registered with Dhan.
     * 
     * @param clientId the Dhan client ID
     * @return the verification result
     */
    @GetMapping("/verify-instance/{clientId}")
    public ResponseEntity<?> verifyInstanceIpRegistration(@PathVariable String clientId) {
        try {
            // Get the instance's IPv6 address
            Optional<String> ipv6 = NetworkUtils.getInstanceIpv6Address();

            if (ipv6.isEmpty()) {
                return ResponseEntity.status(500)
                    .body(Map.of(
                        "verified", false,
                        "error", "Could not determine instance IPv6 address"
                    ));
            }

            String instanceIpv6 = ipv6.get();

            // Get registered IPs from Dhan
            RegisteredIpInfo registeredIps = ipWhitelistService.getRegisteredIps(clientId);

            // Check if instance IPv6 is in primary or secondary IPs
            boolean isPrimary = registeredIps.getPrimaryIP() != null &&
                registeredIps.getPrimaryIP().equals(instanceIpv6);
            boolean isSecondary = registeredIps.getSecondaryIP() != null &&
                registeredIps.getSecondaryIP().equals(instanceIpv6);
            boolean isRegistered = isPrimary || isSecondary;

            Map<String, Object> response = new HashMap<>();
            response.put("verified", isRegistered);
            response.put("instanceIpv6", instanceIpv6);
            response.put("registeredAsPrimary", isPrimary);
            response.put("registeredAsSecondary", isSecondary);
            response.put("allPrimaryIps", registeredIps.getPrimaryIP() != null ? List.of(registeredIps.getPrimaryIP()) : List.of());
            response.put("allSecondaryIps", registeredIps.getSecondaryIP() != null ? List.of(registeredIps.getSecondaryIP()) : List.of());
            response.put("lastModificationDate", registeredIps.getModifyDatePrimary());

            if (isRegistered) {
                logger.info("Instance IPv6 {} is registered for client {} as {}",
                    instanceIpv6, clientId, isPrimary ? "PRIMARY" : "SECONDARY");
            } else {
                logger.warn("Instance IPv6 {} is NOT registered for client {}", instanceIpv6, clientId);
            }

            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            logger.error("Invalid client ID: {}", clientId);
            return ResponseEntity.badRequest()
                .body(Map.of("verified", false, "error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error verifying IP registration for client {}", clientId, e);
            return ResponseEntity.status(500)
                .body(Map.of("verified", false, "error", "Failed to verify IP registration: " + e.getMessage()));
        }
    }

    /**
     * Request model for IP whitelist operations.
     */
    public static class WhitelistIpAddressRequest {
        private String ipAddress;
        private IpFlag ipFlag;

        // Getters and setters
        public String getIpAddress() { return ipAddress; }
        public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress; }

        public IpFlag getIpFlag() { return ipFlag; }
        public void setIpFlag(IpFlag ipFlag) { this.ipFlag = ipFlag; }
    }
}