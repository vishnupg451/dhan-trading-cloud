package vpg.cloudtrading.dhan.model;

import java.util.List;
import java.util.Set;

/**
 * Account-specific context holding all necessary information for a Dhan client account.
 * This model is used by the AccountManager to track and manage multiple client accounts.
 */
public class AccountContext {

    private final String clientId;
    private final String accessToken;
    private final List<String> exchangeSegments;
    private final Set<String> universe;
    private final Object webSocketSession;
    private final Object rateLimiter;
    private AccountStatus status;

    /**
     * Creates a new AccountContext instance.
     *
     * @param clientId           the Dhan client ID
     * @param accessToken        the access token for API authentication
     * @param exchangeSegments   list of enabled exchange segments
     * @param universe           set of instrument tokens for trading
     * @param webSocketSession   WebSocket session reference for real-time data
     * @param rateLimiter        rate limiter instance for API calls
     * @param status             account status (ACTIVE, INACTIVE, ERROR)
     */
    public AccountContext(String clientId, String accessToken, List<String> exchangeSegments,
                          Set<String> universe, Object webSocketSession, Object rateLimiter,
                          AccountStatus status) {
        this.clientId = clientId;
        this.accessToken = accessToken;
        this.exchangeSegments = exchangeSegments;
        this.universe = universe;
        this.webSocketSession = webSocketSession;
        this.rateLimiter = rateLimiter;
        this.status = status;
    }

    /**
     * Gets the Dhan client ID.
     *
     * @return the client ID
     */
    public String getClientId() {
        return clientId;
    }

    /**
     * Gets the access token for API authentication.
     *
     * @return the access token
     */
    public String getAccessToken() {
        return accessToken;
    }

    /**
     * Gets the list of enabled exchange segments.
     *
     * @return list of exchange segments
     */
    public List<String> getExchangeSegments() {
        return exchangeSegments;
    }

    /**
     * Gets the set of instrument tokens (universe) for this account.
     *
     * @return set of instrument tokens
     */
    public Set<String> getUniverse() {
        return universe;
    }

    /**
     * Gets the WebSocket session reference for real-time market data.
     *
     * @return WebSocket session object
     */
    public Object getWebSocketSession() {
        return webSocketSession;
    }

    /**
     * Gets the rate limiter instance for API calls.
     *
     * @return rate limiter object
     */
    public Object getRateLimiter() {
        return rateLimiter;
    }

    /**
     * Gets the current account status.
     *
     * @return account status
     */
    public AccountStatus getStatus() {
        return status;
    }

    /**
     * Sets the account status.
     *
     * @param status the new account status
     */
    public void setStatus(AccountStatus status) {
        this.status = status;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        AccountContext that = (AccountContext) o;
        return clientId.equals(that.clientId);
    }

    @Override
    public int hashCode() {
        return clientId.hashCode();
    }

    @Override
    public String toString() {
        return "AccountContext{" +
                "clientId='" + clientId + '\'' +
                ", status=" + status +
                '}';
    }
}
