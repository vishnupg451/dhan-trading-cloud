package vpg.cloudtrading.dhan.service;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.PutParameterRequest;
import software.amazon.awssdk.services.ssm.model.DeleteParameterRequest;
import software.amazon.awssdk.services.ssm.model.GetParameterRequest;
import software.amazon.awssdk.services.ssm.model.Parameter;

import vpg.cloudtrading.dhan.context.AccountContext;
import vpg.cloudtrading.dhan.model.AccountStatus;
import vpg.cloudtrading.dhan.model.ClientConfig;

/**
 * Implementation of ClientRegistryService using AWS Parameter Store.
 * 
 * Client configurations are stored at: /dhan-trading/{env}/{client-id}/config
 * Client list is stored at: /dhan-trading/{env}/clients/list
 */
@Service
public class ClientRegistryServiceImpl implements ClientRegistryService {

    private static final Logger logger = LoggerFactory.getLogger(ClientRegistryServiceImpl.class);

    private final SsmClient ssmClient;
    private final ObjectMapper objectMapper;
    
    @Value("${dhan.parameter-store.prefix:/dhan-trading/prod}")
    private String parameterStorePrefix;

    public ClientRegistryServiceImpl(SsmClient ssmClient, ObjectMapper objectMapper) {
        this.ssmClient = ssmClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public ClientConfig addClient(ClientConfig clientConfig) {
        String clientId = clientConfig.getClientId();
        String configPath = String.format("%s/%s/config", parameterStorePrefix, clientId);
        
        try {
            // Store PIN and TOTP secret separately as SecureString
            if (clientConfig.getPin() != null) {
                String pinPath = String.format("%s/%s/pin", parameterStorePrefix, clientId);
                ssmClient.putParameter(PutParameterRequest.builder()
                    .name(pinPath)
                    .value(clientConfig.getPin())
                    .type("SecureString")
                    .overwrite(true)
                    .build());
            }
            
            if (clientConfig.getTotpSecret() != null) {
                String totpPath = String.format("%s/%s/totp-secret", parameterStorePrefix, clientId);
                ssmClient.putParameter(PutParameterRequest.builder()
                    .name(totpPath)
                    .value(clientConfig.getTotpSecret())
                    .type("SecureString")
                    .overwrite(true)
                    .build());
            }
            
            // Store main config (without PIN and TOTP secret in JSON)
            String pin = clientConfig.getPin();
            String totpSecret = clientConfig.getTotpSecret();
            clientConfig.setPin(null);
            clientConfig.setTotpSecret(null);
            
            String configJson = objectMapper.writeValueAsString(clientConfig);
            ssmClient.putParameter(PutParameterRequest.builder()
                .name(configPath)
                .value(configJson)
                .type("SecureString")
                .overwrite(true)
                .build());
            
            // Restore values for return
            clientConfig.setPin(pin);
            clientConfig.setTotpSecret(totpSecret);
            
            updateClientList(clientId, true);
            
            logger.info("Added client: {}", clientId);
            return clientConfig;
        } catch (Exception e) {
            logger.error("Failed to add client: {}", clientId, e);
            throw new RuntimeException("Failed to add client: " + clientId, e);
        }
    }

    @Override
    public ClientConfig getClient(String clientId) {
        String configPath = String.format("%s/%s/config", parameterStorePrefix, clientId);
        
        try {
            logger.debug("Reading client config from: {}", configPath);
            Parameter param = ssmClient.getParameter(GetParameterRequest.builder()
                .name(configPath)
                .withDecryption(true)
                .build())
                .parameter();
            String configJson = param.value();
            logger.debug("Client config JSON length: {} chars", configJson.length());
            
            ClientConfig clientConfig = objectMapper.readValue(configJson, ClientConfig.class);
            logger.debug("Parsed client config: clientId={}, enabled={}", clientConfig.getClientId(), clientConfig.isEnabled());
            
            // Read PIN and TOTP secret from separate parameters
            try {
                String pinPath = String.format("%s/%s/pin", parameterStorePrefix, clientId);
                Parameter pinParam = ssmClient.getParameter(GetParameterRequest.builder()
                    .name(pinPath)
                    .withDecryption(true)
                    .build())
                    .parameter();
                clientConfig.setPin(pinParam.value());
            } catch (Exception e) {
                // PIN not set, ignore
                logger.debug("PIN not found for client: {}", clientId);
            }
            
            try {
                String totpPath = String.format("%s/%s/totp-secret", parameterStorePrefix, clientId);
                Parameter totpParam = ssmClient.getParameter(GetParameterRequest.builder()
                    .name(totpPath)
                    .withDecryption(true)
                    .build())
                    .parameter();
                clientConfig.setTotpSecret(totpParam.value());
            } catch (Exception e) {
                // TOTP secret not set, ignore
                logger.debug("TOTP secret not found for client: {}", clientId);
            }
            
            return clientConfig;
        } catch (Exception e) {
            logger.warn("Client not found: {}, path: {}, error: {}", clientId, configPath, e.getMessage());
            return null;
        }
    }

    @Override
    public List<ClientConfig> getAllClients() {
        List<ClientConfig> clients = new ArrayList<>();
        
        try {
            String listPath = String.format("%s/clients/list", parameterStorePrefix);
            logger.debug("Reading client list from: {}", listPath);
            
            Parameter listParam = ssmClient.getParameter(GetParameterRequest.builder()
                .name(listPath)
                .withDecryption(true)
                .build())
                .parameter();
            String listJson = listParam.value();
            logger.debug("Client list JSON: {}", listJson);
            
            List<String> clientIds = objectMapper.readValue(listJson, new TypeReference<List<String>>() {});
            logger.info("Found {} client IDs in list", clientIds.size());
            
            for (String cid : clientIds) {
                logger.debug("Fetching config for client: {}", cid);
                ClientConfig client = getClient(cid);
                if (client != null) {
                    clients.add(client);
                    logger.debug("Successfully loaded client: {}", cid);
                } else {
                    logger.warn("Client config not found for ID: {}", cid);
                }
            }
        } catch (Exception e) {
            logger.error("Failed to get all clients from path: {}/clients/list", parameterStorePrefix, e);
        }
        
        return clients;
    }

    @Override
    public ClientConfig updateClient(String clientId, ClientConfig clientConfig) {
        String configPath = String.format("%s/%s/config", parameterStorePrefix, clientId);
        
        try {
            // Update PIN and TOTP secret separately if provided
            if (clientConfig.getPin() != null) {
                String pinPath = String.format("%s/%s/pin", parameterStorePrefix, clientId);
                ssmClient.putParameter(PutParameterRequest.builder()
                    .name(pinPath)
                    .value(clientConfig.getPin())
                    .type("SecureString")
                    .overwrite(true)
                    .build());
            }
            
            if (clientConfig.getTotpSecret() != null) {
                String totpPath = String.format("%s/%s/totp-secret", parameterStorePrefix, clientId);
                ssmClient.putParameter(PutParameterRequest.builder()
                    .name(totpPath)
                    .value(clientConfig.getTotpSecret())
                    .type("SecureString")
                    .overwrite(true)
                    .build());
            }
            
            // Store main config (without PIN and TOTP secret in JSON)
            String pin = clientConfig.getPin();
            String totpSecret = clientConfig.getTotpSecret();
            clientConfig.setPin(null);
            clientConfig.setTotpSecret(null);
            
            String configJson = objectMapper.writeValueAsString(clientConfig);
            ssmClient.putParameter(PutParameterRequest.builder()
                .name(configPath)
                .value(configJson)
                .type("SecureString")
                .overwrite(true)
                .build());
            
            // Restore values for return
            clientConfig.setPin(pin);
            clientConfig.setTotpSecret(totpSecret);
            
            logger.info("Updated client: {}", clientId);
            return clientConfig;
        } catch (Exception e) {
            logger.error("Failed to update client: {}", clientId, e);
            throw new RuntimeException("Failed to update client: " + clientId, e);
        }
    }

    @Override
    public void removeClient(String clientId) {
        String configPath = String.format("%s/%s/config", parameterStorePrefix, clientId);
        
        try {
            ssmClient.deleteParameter(DeleteParameterRequest.builder()
                .name(configPath)
                .build());
            updateClientList(clientId, false);
            
            logger.info("Removed client: {}", clientId);
        } catch (Exception e) {
            logger.error("Failed to remove client: {}", clientId, e);
            throw new RuntimeException("Failed to remove client: " + clientId, e);
        }
    }

    @Override
    public AccountStatus getClientStatus(String clientId) {
        ClientConfig client = getClient(clientId);
        return client != null ? client.getStatus() : AccountStatus.UNKNOWN;
    }

    @Override
    public void updateClientStatus(String clientId, AccountStatus status) {
        ClientConfig client = getClient(clientId);
        if (client != null) {
            client.setStatus(status);
            updateClient(clientId, client);
        }
    }

    @Override
    public void updateClientCredentials(String clientId, String pin, String totpSecret) {
        // Store PIN as SecureString
        String pinPath = String.format("%s/%s/pin", parameterStorePrefix, clientId);
        ssmClient.putParameter(PutParameterRequest.builder()
            .name(pinPath)
            .value(pin)
            .type("SecureString")
            .overwrite(true)
            .build());
        
        // Store TOTP secret as SecureString
        String totpPath = String.format("%s/%s/totp-secret", parameterStorePrefix, clientId);
        ssmClient.putParameter(PutParameterRequest.builder()
            .name(totpPath)
            .value(totpSecret)
            .type("SecureString")
            .overwrite(true)
            .build());
        
        logger.info("Updated credentials for client: {}", clientId);
    }

    /**
     * Initialize account context for a specific client.
     * This sets the thread-local context that the DhanAuthInterceptor uses.
     * 
     * @param clientId the client ID to initialize
     */
    public void initializeAccountContext(String clientId) {
        ClientConfig client = getClient(clientId);
        if (client != null && client.isEnabled()) {
            AccountContext.setCurrentContext(clientId, client.getAccessToken());
            updateClientStatus(clientId, AccountStatus.ACTIVE);
            logger.info("Initialized account context for client: {}", clientId);
        } else {
            logger.warn("Client not found or disabled: {}", clientId);
        }
    }

    /**
     * Clear the account context for the current thread.
     */
    public void clearAccountContext() {
        AccountContext.clearContext();
    }

    /**
     * Update the client list in Parameter Store.
     * 
     * @param clientId the client ID to add/remove
     * @param add true to add, false to remove
     */
    private void updateClientList(String clientId, boolean add) {
        String listPath = String.format("%s/clients/list", parameterStorePrefix);
        
        try {
            List<String> clientIds = new ArrayList<>();
            
            // Get existing list
            try {
                Parameter listParam = ssmClient.getParameter(GetParameterRequest.builder()
                    .name(listPath)
                    .withDecryption(true)
                    .build())
                    .parameter();
                String listJson = listParam.value();
                clientIds = objectMapper.readValue(listJson, new TypeReference<List<String>>() {});
            } catch (Exception e) {
                // List doesn't exist yet, start fresh
            }
            
            if (add) {
                if (!clientIds.contains(clientId)) {
                    clientIds.add(clientId);
                }
            } else {
                clientIds.remove(clientId);
            }
            
            String listJson = objectMapper.writeValueAsString(clientIds);
            ssmClient.putParameter(PutParameterRequest.builder()
                .name(listPath)
                .value(listJson)
                .type("SecureString")
                .overwrite(true)
                .build());
        } catch (Exception e) {
            logger.error("Failed to update client list", e);
        }
    }
}
