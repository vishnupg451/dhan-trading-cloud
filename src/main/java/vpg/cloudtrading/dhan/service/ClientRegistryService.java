package vpg.cloudtrading.dhan.service;

import java.util.List;

import vpg.cloudtrading.dhan.model.AccountStatus;
import vpg.cloudtrading.dhan.model.ClientConfig;

/**
 * Service interface for managing client registry operations.
 * Handles CRUD operations for Dhan client accounts stored in Parameter Store.
 * 
 * Storage: AWS Parameter Store at /dhan-trading/prod/{client-id}/
 * Client list stored at: /dhan-trading/prod/clients/list
 */
public interface ClientRegistryService {

    /**
     * Add a new client to the registry.
     * 
     * @param clientConfig the client configuration to add
     * @return the added client configuration
     */
    ClientConfig addClient(ClientConfig clientConfig);

    /**
     * Get a specific client by ID.
     * 
     * @param clientId the client ID
     * @return the client configuration, or null if not found
     */
    ClientConfig getClient(String clientId);

    /**
     * Get all clients in the registry.
     * 
     * @return list of all client configurations
     */
    List<ClientConfig> getAllClients();

    /**
     * Update an existing client configuration.
     * 
     * @param clientId the client ID to update
     * @param clientConfig the updated client configuration
     * @return the updated client configuration
     */
    ClientConfig updateClient(String clientId, ClientConfig clientConfig);

    /**
     * Remove a client from the registry.
     * 
     * @param clientId the client ID to remove
     */
    void removeClient(String clientId);

    /**
     * Get the status of a specific client.
     * 
     * @param clientId the client ID
     * @return the account status
     */
    AccountStatus getClientStatus(String clientId);

    /**
     * Update the status of a client.
     * 
     * @param clientId the client ID
     * @param status the new status
     */
    void updateClientStatus(String clientId, AccountStatus status);

    /**
     * Update client credentials (PIN and TOTP secret) for automated token renewal.
     * Stores credentials as SecureString in Parameter Store.
     * 
     * @param clientId the client ID
     * @param pin the 6-digit PIN
     * @param totpSecret the Base32-encoded TOTP secret
     */
    void updateClientCredentials(String clientId, String pin, String totpSecret);
}
