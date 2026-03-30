package vpg.cloudtrading.dhan.context;

import java.util.Objects;

/**
 * Context holder for Dhan API client account information.
 * 
 * Uses thread-local storage to maintain account context across the request lifecycle.
 * This allows the DhanAuthInterceptor to access client credentials without passing
 * them explicitly through method parameters.
 */
public class AccountContext {

    private static final ThreadLocal<AccountContext> CONTEXT_HOLDER = new ThreadLocal<>();

    private final String clientId;
    private final String accessToken;

    private AccountContext(String clientId, String accessToken) {
        this.clientId = clientId;
        this.accessToken = accessToken;
    }

    /**
     * Get the current account context for the thread.
     * 
     * @return the current account context, or null if not set
     */
    public static AccountContext getCurrentContext() {
        return CONTEXT_HOLDER.get();
    }

    /**
     * Set the account context for the current thread.
     * 
     * @param clientId the Dhan client ID
     * @param accessToken the access token
     */
    public static void setCurrentContext(String clientId, String accessToken) {
        Objects.requireNonNull(clientId, "clientId cannot be null");
        Objects.requireNonNull(accessToken, "accessToken cannot be null");
        CONTEXT_HOLDER.set(new AccountContext(clientId, accessToken));
    }

    /**
     * Clear the account context for the current thread.
     */
    public static void clearContext() {
        CONTEXT_HOLDER.remove();
    }

    /**
     * Get the client ID.
     * 
     * @return the client ID
     */
    public String getClientId() {
        return clientId;
    }

    /**
     * Get the access token.
     * 
     * @return the access token
     */
    public String getAccessToken() {
        return accessToken;
    }
}
