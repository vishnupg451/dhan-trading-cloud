package vpg.cloudtrading.dhan.controller;

import java.net.URI;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import vpg.cloudtrading.dhan.model.AuditLog;
import vpg.cloudtrading.dhan.model.ClientConfig;
import vpg.cloudtrading.dhan.service.AccountManager;
import vpg.cloudtrading.dhan.service.AuditLoggingService;
import vpg.cloudtrading.dhan.service.ClientRegistryService;
/**
 * Configuration controller for managing client accounts.
 * Protected by Basic Authentication.
 *
 * Endpoints:
 * - POST /api/config/clients - Add a new client
 * - GET /api/config/clients - List all clients
 * - GET /api/config/clients/{clientId} - Get a specific client
 * - PUT /api/config/clients/{clientId} - Update a client
 * - DELETE /api/config/clients/{clientId} - Remove a client
 * - GET /api/config/clients/{clientId}/status - Get client status
 * - POST /api/config/clients/{clientId}/refresh - Refresh client configuration in memory
 * - GET /api/config/audit-logs/{clientId}?date=yyyy-MM-dd - Retrieve audit logs from S3
 */
@RestController
@RequestMapping("/api/config")
public class ConfigurationController {

    private final ClientRegistryService clientRegistryService;
    private final AccountManager accountManager;
    private final AuditLoggingService auditLoggingService;

    public ConfigurationController(ClientRegistryService clientRegistryService,
                                   AccountManager accountManager,
                                   AuditLoggingService auditLoggingService) {
        this.clientRegistryService = clientRegistryService;
        this.accountManager = accountManager;
        this.auditLoggingService = auditLoggingService;
    }

    /**
     * List all configured Dhan client accounts.
     *
     * @return List of all client configurations
     */
    @GetMapping("/clients")
    public ResponseEntity<?> getAllClients() {
        try {
            var clients = clientRegistryService.getAllClients();
            return ResponseEntity.ok(clients);
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to retrieve clients", "message", e.getMessage()));
        }
    }

    /**
     * Get a specific client by ID.
     *
     * @param clientId the client ID
     * @return The client configuration
     */
    @GetMapping("/clients/{clientId}")
    public ResponseEntity<?> getClient(@PathVariable String clientId) {
        try {
            var client = clientRegistryService.getClient(clientId);
            if (client == null) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.ok(client);
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to retrieve client", "message", e.getMessage()));
        }
    }

    /**
     * Add a new Dhan client to the registry.
     *
     * @param request the client configuration request
     * @return The created client configuration
     */
    @PostMapping("/clients")
    public ResponseEntity<?> addClient(@RequestBody AddClientRequest request) {
        try {
            // Validate required fields
            if (request.getClientId() == null || request.getClientId().trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Validation failed", "field", "clientId", "message", "Client ID is required"));
            }
            if (request.getName() == null || request.getName().trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Validation failed", "field", "name", "message", "Client name is required"));
            }
            if (request.getAccessToken() == null || request.getAccessToken().trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Validation failed", "field", "accessToken", "message", "Access token is required"));
            }

            // Create client config
            Boolean isEnabled = request.isEnabled();
            boolean enabled = isEnabled != null ? isEnabled : true;
            var clientConfig = new ClientConfig(
                    request.getClientId(),
                    request.getName(),
                    request.getAccessToken(),
                    enabled,
                    LocalDateTime.now()
            );

            // Add client to registry
            var addedClient = clientRegistryService.addClient(clientConfig);

            // Initialize account context if client is enabled
            if (addedClient.isEnabled()) {
                try {
                    accountManager.initializeAccount(addedClient.getClientId());
                } catch (Exception e) {
                    // Log but don't fail the add operation
                    // Account context can be initialized via refresh endpoint or on restart
                }
            }

            // Return 201 Created with location header
            URI location = URI.create("/api/config/clients/" + addedClient.getClientId());

            // Audit log: client account added
            auditLoggingService.log(addedClient.getClientId(), "CLIENT_ACCOUNT_ADDED",
                    "CLIENT_ACCOUNT", addedClient.getClientId(),
                    "Client account added: " + addedClient.getName(),
                    null, "enabled=" + addedClient.isEnabled(), "admin");

            return ResponseEntity.created(location).body(addedClient);

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Validation failed", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to add client", "message", e.getMessage()));
        }
    }

    /**
     * Update an existing client configuration.
     *
     * @param clientId the client ID to update
     * @param request the updated client configuration
     * @return The updated client configuration
     */
    @PutMapping("/clients/{clientId}")
    public ResponseEntity<?> updateClient(@PathVariable String clientId, @RequestBody UpdateClientRequest request) {
        try {
            // Check if client exists
            var existingClient = clientRegistryService.getClient(clientId);
            if (existingClient == null) {
                return ResponseEntity.notFound().build();
            }

            // Build updated client config
            Boolean isEnabled = request.isEnabled();
            boolean enabled = isEnabled != null ? isEnabled : existingClient.isEnabled();
            var updatedClient = new ClientConfig(
                    clientId,
                    request.getName() != null ? request.getName() : existingClient.getName(),
                    existingClient.getAccessToken(),
                    enabled,
                    existingClient.getAddedAt()
            );
            updatedClient.setLastActiveAt(existingClient.getLastActiveAt());
            updatedClient.setStatus(existingClient.getStatus());
            
            // Update exchange segments if provided
            if (request.getExchangeSegments() != null) {
                updatedClient.setExchangeSegments(request.getExchangeSegments());
            }
            
            // Update universe if provided
            if (request.getUniverse() != null) {
                updatedClient.setUniverse(request.getUniverse());
            }

            // Update client
            var updated = clientRegistryService.updateClient(clientId, updatedClient);

            // Audit log: client account modified
            auditLoggingService.log(clientId, "CLIENT_ACCOUNT_MODIFIED",
                    "CLIENT_ACCOUNT", clientId,
                    "Client account updated",
                    "name=" + existingClient.getName() + ", enabled=" + existingClient.isEnabled(),
                    "name=" + updated.getName() + ", enabled=" + updated.isEnabled(), "admin");

            // Audit log: universe modified (if changed)
            if (request.getUniverse() != null) {
                String oldUniverse = existingClient.getUniverse() != null ? existingClient.getUniverse().toString() : "[]";
                String newUniverse = request.getUniverse().toString();
                if (!oldUniverse.equals(newUniverse)) {
                    auditLoggingService.log(clientId, "UNIVERSE_MODIFIED",
                            "UNIVERSE", clientId,
                            "Trading universe updated",
                            oldUniverse, newUniverse, "admin");
                }
            }

            // Audit log: client disabled
            if (existingClient.isEnabled() && !updated.isEnabled()) {
                auditLoggingService.log(clientId, "CLIENT_ACCOUNT_DISABLED",
                        "CLIENT_ACCOUNT", clientId,
                        "Client account disabled", "enabled=true", "enabled=false", "admin");
            }

            // Refresh account context if client is enabled
            if (updated.isEnabled()) {
                try {
                    accountManager.refreshAccountConfiguration(clientId);
                } catch (Exception e) {
                    // Log but don't fail the update
                    // Account context will be initialized on next request or manual refresh
                }
            }

            return ResponseEntity.ok(updated);

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Validation failed", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to update client", "message", e.getMessage()));
        }
    }

    /**
     * Remove a client from the registry.
     *
     * @param clientId the client ID to remove
     * @return 204 No Content on success
     */
    @DeleteMapping("/clients/{clientId}")
    public ResponseEntity<?> removeClient(@PathVariable String clientId) {
        try {
            var existingClient = clientRegistryService.getClient(clientId);
            if (existingClient == null) {
                return ResponseEntity.notFound().build();
            }

            // Shutdown account context before removing from registry
            try {
                accountManager.shutdownAccount(clientId);
            } catch (Exception e) {
                // Log but don't fail the delete operation
            }

            clientRegistryService.removeClient(clientId);

            // Audit log: client account removed
            auditLoggingService.log(clientId, "CLIENT_ACCOUNT_MODIFIED",
                    "CLIENT_ACCOUNT", clientId,
                    "Client account removed: " + existingClient.getName(),
                    "enabled=" + existingClient.isEnabled(), null, "admin");

            return ResponseEntity.noContent().build();

        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to remove client", "message", e.getMessage()));
        }
    }

    /**
     * Get the status of a specific client.
     *
     * @param clientId the client ID
     * @return The client status
     */
    @GetMapping("/clients/{clientId}/status")
    public ResponseEntity<?> getClientStatus(@PathVariable String clientId) {
        try {
            var status = clientRegistryService.getClientStatus(clientId);
            if (status == null) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.ok(Map.of("clientId", clientId, "status", status));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to retrieve client status", "message", e.getMessage()));
        }
    }

    /**
     * Refresh client configuration from Parameter Store into in-memory account context.
     * Use this after manually updating client config in Parameter Store to avoid restart.
     *
     * @param clientId the client ID to refresh
     * @return Success message
     */
    @PostMapping("/clients/{clientId}/refresh")
    public ResponseEntity<?> refreshClient(@PathVariable String clientId) {
        try {
            var existingClient = clientRegistryService.getClient(clientId);
            if (existingClient == null) {
                return ResponseEntity.status(404)
                        .body(Map.of("error", "Client not found", "clientId", clientId));
            }

            accountManager.refreshAccountConfiguration(clientId);

            return ResponseEntity.ok(Map.of(
                    "message", "Client configuration refreshed successfully",
                    "clientId", clientId
            ));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to refresh client", "message", e.getMessage()));
        }
    }

    /**
     * Update client credentials (PIN and TOTP secret) for automated token renewal.
     *
     * @param clientId the client ID
     * @param request the credentials update request
     * @return Success message or validation error
     */
    @PutMapping("/clients/{clientId}/credentials")
    public ResponseEntity<?> updateCredentials(@PathVariable String clientId, 
                                               @RequestBody UpdateCredentialsRequest request) {
        try {
            // Check if client exists
            var existingClient = clientRegistryService.getClient(clientId);
            if (existingClient == null) {
                return ResponseEntity.notFound().build();
            }

            // Validate PIN (exactly 6 digits, numeric only)
            if (request.getPin() == null || !request.getPin().matches("^\\d{6}$")) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Validation failed", 
                                   "field", "pin", 
                                   "message", "PIN must be exactly 6 numeric digits"));
            }

            // Validate TOTP secret (valid Base32 encoding)
            if (request.getTotpSecret() == null || !isValidBase32(request.getTotpSecret())) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Validation failed", 
                                   "field", "totpSecret", 
                                   "message", "TOTP secret must be valid Base32 encoding"));
            }

            // Update credentials via service
            clientRegistryService.updateClientCredentials(clientId, request.getPin(), request.getTotpSecret());

            // Audit log: credentials updated (never log actual credential values)
            auditLoggingService.log(clientId, "CONFIG_PARAMETER_CHANGED",
                    "CREDENTIALS", clientId,
                    "Client credentials (PIN, TOTP secret) updated",
                    null, null, "admin");

            return ResponseEntity.ok(Map.of(
                    "message", "Credentials updated successfully",
                    "clientId", clientId
            ));

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Validation failed", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to update credentials", "message", e.getMessage()));
        }
    }

    /**
     * Retrieve audit logs for a specific client on a given date.
     *
     * @param clientId the client ID (or "global" for system-wide audit logs)
     * @param date     date in yyyy-MM-dd format (defaults to today)
     * @return List of audit log entries
     */
    @GetMapping("/audit-logs/{clientId}")
    public ResponseEntity<?> getAuditLogs(@PathVariable String clientId,
                                          @RequestParam(required = false) String date) {
        try {
            // Default to today if no date provided
            String queryDate = date;
            if (queryDate == null || queryDate.isBlank()) {
                queryDate = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE);
            }

            // Validate date format (yyyy-MM-dd)
            try {
                LocalDate.parse(queryDate, DateTimeFormatter.ISO_LOCAL_DATE);
            } catch (DateTimeParseException e) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Invalid date format", "message", "Date must be in yyyy-MM-dd format"));
            }

            List<AuditLog> logs = auditLoggingService.getAuditLogs(clientId, queryDate);
            return ResponseEntity.ok(Map.of(
                    "clientId", clientId,
                    "date", queryDate,
                    "count", logs.size(),
                    "logs", logs
            ));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to retrieve audit logs", "message", e.getMessage()));
        }
    }

    /**
     * Validate Base32 encoding.
     * Base32 alphabet: A-Z, 2-7, and optional padding with =
     *
     * @param value the value to validate
     * @return true if valid Base32, false otherwise
     */
    private boolean isValidBase32(String value) {
        if (value == null || value.isEmpty()) {
            return false;
        }
        // Base32 alphabet: A-Z (uppercase), 2-7, and optional padding with =
        // Length must be multiple of 8 (with padding) or valid without padding
        return value.matches("^[A-Z2-7]+=*$") && (value.length() % 8 == 0 || !value.contains("="));
    }

    // Request DTOs

    /**
     * Request DTO for adding a new client.
     */
    public static class AddClientRequest {
        private String clientId;
        private String name;
        private String accessToken;
        private Boolean enabled;

        // Getters and Setters
        public String getClientId() { return clientId; }
        public void setClientId(String clientId) { this.clientId = clientId; }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getAccessToken() { return accessToken; }
        public void setAccessToken(String accessToken) { this.accessToken = accessToken; }

        public Boolean isEnabled() { return enabled; }
        public void setEnabled(Boolean enabled) { this.enabled = enabled; }
    }

    /**
     * Request DTO for updating a client.
     */
    public static class UpdateClientRequest {
        private String name;
        private Boolean enabled;
        private java.util.List<String> exchangeSegments;
        private java.util.Set<String> universe;

        // Getters and Setters
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public Boolean isEnabled() { return enabled; }
        public void setEnabled(Boolean enabled) { this.enabled = enabled; }

        public java.util.List<String> getExchangeSegments() { return exchangeSegments; }
        public void setExchangeSegments(java.util.List<String> exchangeSegments) { this.exchangeSegments = exchangeSegments; }

        public java.util.Set<String> getUniverse() { return universe; }
        public void setUniverse(java.util.Set<String> universe) { this.universe = universe; }
    }

    /**
     * Request DTO for updating client credentials (PIN and TOTP secret).
     */
    public static class UpdateCredentialsRequest {
        private String pin;
        private String totpSecret;

        // Getters and Setters
        public String getPin() { return pin; }
        public void setPin(String pin) { this.pin = pin; }

        public String getTotpSecret() { return totpSecret; }
        public void setTotpSecret(String totpSecret) { this.totpSecret = totpSecret; }
    }
}
