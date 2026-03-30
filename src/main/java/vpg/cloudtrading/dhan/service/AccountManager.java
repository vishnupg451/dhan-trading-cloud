package vpg.cloudtrading.dhan.service;

import vpg.cloudtrading.dhan.model.AccountContext;
import vpg.cloudtrading.dhan.model.AccountStatus;

import java.util.List;

/**
 * Interface for managing multiple Dhan client accounts and their lifecycle.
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
public interface AccountManager {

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
    void initializeAccount(String clientId);

    /**
     * Shuts down a client account and releases all associated resources.
     * <p>
     * This method closes WebSocket connections, clears rate limiter state,
     * and marks the account as INACTIVE.
     *
     * @param clientId the Dhan client ID to shutdown
     * @throws IllegalArgumentException if clientId is null or empty
     */
    void shutdownAccount(String clientId);

    /**
     * Gets the account context for a specific client ID.
     *
     * @param clientId the Dhan client ID
     * @return the AccountContext for the client, or null if not found
     * @throws IllegalArgumentException if clientId is null or empty
     */
    AccountContext getAccountContext(String clientId);

    /**
     * Gets a list of all active client account IDs.
     *
     * @return list of active client IDs
     */
    List<String> getActiveAccounts();

    /**
     * Gets the current status of a client account.
     *
     * @param clientId the Dhan client ID
     * @return the AccountStatus for the client, or null if not found
     * @throws IllegalArgumentException if clientId is null or empty
     */
    AccountStatus getAccountStatus(String clientId);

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
    void refreshAccountConfiguration(String clientId);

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
    boolean checkAndIncrementRateLimit(String clientId, int rateLimit);

    /**
     * Resets the rate limit counter for a client.
     * <p>
     * This method resets the rate limit counter to zero, typically called after
     * a rate limit window expires.
     *
     * @param clientId the Dhan client ID
     * @throws IllegalArgumentException if clientId is null or empty
     */
    void resetRateLimit(String clientId);
}
