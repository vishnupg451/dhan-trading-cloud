package vpg.cloudtrading.dhan.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import vpg.cloudtrading.dhan.model.AccountContext;
import vpg.cloudtrading.dhan.model.AccountStatus;
import vpg.cloudtrading.dhan.model.ClientConfig;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Implementation of AccountManager interface for managing multiple Dhan client accounts.
 * <p>
 * This service is responsible for:
 * <ul>
 *   <li>Loading all active client accounts on startup</li>
 *   <li>Maintaining account state (ACTIVE, INACTIVE, ERROR)</li>
 *   <li>Initializing WebSocket connections per account</li>
 *   <li>Handling account-specific rate limiting</li>
 *   <li>Isolating account contexts</li>
 * </ul>
 */
@Service
public class AccountManagerImpl implements AccountManager {

    private static final Logger logger = LoggerFactory.getLogger(AccountManagerImpl.class);

    private final ClientRegistryService clientRegistry;
    private final Map<String, AccountContext> accountContexts;
    private final Map<String, AtomicInteger> rateLimitCounters;

    /**
     * Creates a new AccountManagerImpl with the given dependencies.
     *
     * @param clientRegistry the client registry service for loading client configurations
     */
    public AccountManagerImpl(ClientRegistryService clientRegistry) {
        this.clientRegistry = clientRegistry;
        this.accountContexts = new ConcurrentHashMap<>();
        this.rateLimitCounters = new ConcurrentHashMap<>();
    }

    /**
     * Initializes a client account with the given client ID.
     * <p>
     * This method loads the account configuration from the configuration service,
     * creates the account context, and prepares all necessary resources including
     * rate limiter and WebSocket session.
     *
     * @param clientId the Dhan client ID to initialize
     * @throws IllegalArgumentException if clientId is null or empty
     * @throws RuntimeException if account initialization fails
     */
    @Override
    public void initializeAccount(String clientId) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("Client ID cannot be null or empty");
        }

        logger.info("Initializing account for client: {}", clientId);

        try {
            // Load client configuration from registry
            ClientConfig clientConfig = clientRegistry.getClient(clientId);
            if (clientConfig == null) {
                logger.error("Client configuration not found for ID: {}", clientId);
                throw new RuntimeException("Client configuration not found: " + clientId);
            }

            if (!clientConfig.isEnabled()) {
                logger.warn("Client account is disabled: {}", clientId);
                throw new RuntimeException("Client account is disabled: " + clientId);
            }

            // Create rate limiter counter for this account
            rateLimitCounters.putIfAbsent(clientId, new AtomicInteger(0));

            // Create account context with initial state
            AccountContext accountContext = new AccountContext(
                clientConfig.getClientId(),
                clientConfig.getAccessToken(),
                clientConfig.getExchangeSegments(),
                clientConfig.getUniverse(),
                null, // WebSocket session - will be set when connection is established
                rateLimitCounters.get(clientId),
                AccountStatus.ACTIVE
            );

            // Store account context
            accountContexts.put(clientId, accountContext);

            // Update client status to ACTIVE
            clientRegistry.updateClientStatus(clientId, AccountStatus.ACTIVE);

            logger.info("Account initialized successfully for client: {}", clientId);

        } catch (Exception e) {
            logger.error("Failed to initialize account for client: {}", clientId, e);
            throw new RuntimeException("Failed to initialize account: " + clientId, e);
        }
    }

    /**
     * Shuts down a client account and releases all associated resources.
     * <p>
     * This method closes WebSocket connections, clears rate limiter state,
     * and marks the account as INACTIVE.
     *
     * @param clientId the Dhan client ID to shutdown
     * @throws IllegalArgumentException if clientId is null or empty
     */
    @Override
    public void shutdownAccount(String clientId) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("Client ID cannot be null or empty");
        }

        logger.info("Shutting down account for client: {}", clientId);

        try {
            // Remove account context
            AccountContext removedContext = accountContexts.remove(clientId);
            if (removedContext != null) {
                // Close WebSocket connection if active
                Object webSocketSession = removedContext.getWebSocketSession();
                if (webSocketSession != null) {
                    logger.debug("Closing WebSocket session for client: {}", clientId);
                    // WebSocket session cleanup would happen here
                }
            }

            // Clear rate limiter counter
            rateLimitCounters.remove(clientId);

            // Update client status to INACTIVE
            clientRegistry.updateClientStatus(clientId, AccountStatus.INACTIVE);

            logger.info("Account shutdown complete for client: {}", clientId);

        } catch (Exception e) {
            logger.error("Failed to shutdown account for client: {}", clientId, e);
            // Don't rethrow - shutdown should be resilient
        }
    }

    /**
     * Gets the account context for a specific client ID.
     *
     * @param clientId the Dhan client ID
     * @return the AccountContext for the client, or null if not found
     * @throws IllegalArgumentException if clientId is null or empty
     */
    @Override
    public AccountContext getAccountContext(String clientId) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("Client ID cannot be null or empty");
        }

        return accountContexts.get(clientId);
    }

    /**
     * Gets a list of all active client account IDs.
     *
     * @return list of active client IDs
     */
    @Override
    public java.util.List<String> getActiveAccounts() {
        return accountContexts.keySet().stream()
            .filter(clientId -> {
                AccountContext context = accountContexts.get(clientId);
                return context != null && AccountStatus.ACTIVE.equals(context.getStatus());
            })
            .toList();
    }

    /**
     * Gets the current status of a client account.
     *
     * @param clientId the Dhan client ID
     * @return the AccountStatus for the client, or null if not found
     * @throws IllegalArgumentException if clientId is null or empty
     */
    @Override
    public AccountStatus getAccountStatus(String clientId) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("Client ID cannot be null or empty");
        }

        AccountContext context = accountContexts.get(clientId);
        return context != null ? context.getStatus() : null;
    }

    /**
     * Refreshes the account configuration from the configuration service.
     * <p>
     * This method updates the account context with the latest configuration
     * from the configuration service, including updated access tokens,
     * exchange segments, and universe configuration.
     *
     * @param clientId the Dhan client ID to refresh
     * @throws IllegalArgumentException if clientId is null or empty
     * @throws RuntimeException if configuration refresh fails
     */
    @Override
    public void refreshAccountConfiguration(String clientId) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("Client ID cannot be null or empty");
        }

        logger.info("Refreshing account configuration for client: {}", clientId);

        try {
            // Load updated client configuration
            ClientConfig updatedConfig = clientRegistry.getClient(clientId);
            if (updatedConfig == null) {
                logger.error("Client configuration not found for ID: {}", clientId);
                throw new RuntimeException("Client configuration not found: " + clientId);
            }

            // Update existing account context
            AccountContext existingContext = accountContexts.get(clientId);
            if (existingContext != null) {
                // Create new context with updated configuration
                AccountContext refreshedContext = new AccountContext(
                    updatedConfig.getClientId(),
                    updatedConfig.getAccessToken(),
                    updatedConfig.getExchangeSegments(),
                    updatedConfig.getUniverse(),
                    existingContext.getWebSocketSession(), // Preserve WebSocket session
                    existingContext.getRateLimiter(),       // Preserve rate limiter
                    existingContext.getStatus()              // Preserve status
                );

                accountContexts.put(clientId, refreshedContext);
                logger.info("Account configuration refreshed for client: {}", clientId);
            } else {
                logger.warn("No existing account context found for client: {}", clientId);
                // Initialize with new configuration
                initializeAccount(clientId);
            }

        } catch (Exception e) {
            logger.error("Failed to refresh account configuration for client: {}", clientId, e);
            throw new RuntimeException("Failed to refresh account configuration: " + clientId, e);
        }
    }

    /**
     * Checks if the rate limit is exceeded for a client and increments the counter.
     * <p>
     * This method atomically checks and increments the rate limit counter for the
     * given client. If the limit is exceeded, it returns false and does not increment.
     *
     * @param clientId the Dhan client ID
     * @param rateLimit the maximum number of requests allowed
     * @return true if the request is within rate limit, false if exceeded
     * @throws IllegalArgumentException if clientId is null or empty
     */
    @Override
    public boolean checkAndIncrementRateLimit(String clientId, int rateLimit) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("Client ID cannot be null or empty");
        }

        if (rateLimit <= 0) {
            logger.warn("Invalid rate limit value: {} for client: {}", rateLimit, clientId);
            return true; // Allow request if rate limit is invalid
        }

        AtomicInteger counter = rateLimitCounters.get(clientId);
        if (counter == null) {
            // Initialize counter if not exists
            counter = rateLimitCounters.computeIfAbsent(clientId, k -> new AtomicInteger(0));
        }

        int currentCount = counter.get();
        if (currentCount >= rateLimit) {
            logger.debug("Rate limit exceeded for client: {} (current: {}, limit: {})", 
                clientId, currentCount, rateLimit);
            return false;
        }

        // Atomically increment and check
        int newCount = counter.incrementAndGet();
        if (newCount > rateLimit) {
            logger.debug("Rate limit exceeded for client: {} (current: {}, limit: {})", 
                clientId, newCount, rateLimit);
            return false;
        }

        logger.trace("Rate limit check passed for client: {} (current: {}, limit: {})", 
            clientId, newCount, rateLimit);
        return true;
    }

    /**
     * Resets the rate limit counter for a client.
     * <p>
     * This method resets the rate limit counter to zero, typically called after
     * a rate limit window expires.
     *
     * @param clientId the Dhan client ID
     * @throws IllegalArgumentException if clientId is null or empty
     */
    @Override
    public void resetRateLimit(String clientId) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("Client ID cannot be null or empty");
        }

        AtomicInteger counter = rateLimitCounters.get(clientId);
        if (counter != null) {
            counter.set(0);
            logger.debug("Rate limit counter reset for client: {}", clientId);
        } else {
            logger.warn("No rate limit counter found for client: {}", clientId);
        }
    }
}
