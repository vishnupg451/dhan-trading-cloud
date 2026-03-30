package vpg.cloudtrading.dhan.websocket;

/**
 * Interface for managing WebSocket connections for real-time market data.
 * <p>
 * This interface provides methods to:
 * <ul>
 *   <li>Establish and manage WebSocket connections per client</li>
 *   <li>Subscribe/unsubscribe to market data for instruments</li>
 *   <li>Handle automatic reconnection with exponential backoff</li>
 *   <li>Support different subscription modes (ticker, quote, depth)</li>
 * </ul>
 */
public interface WebSocketHandler {

    /**
     * Establishes a WebSocket connection for the given client.
     * <p>
     * This method connects to the Dhan WebSocket server using the client's
     * access token for authentication. If a connection already exists,
     * it will be reused.
     *
     * @param clientId the Dhan client ID for which to establish the connection
     * @throws IllegalArgumentException if clientId is null or empty
     * @throws RuntimeException if connection establishment fails
     */
    void connect(String clientId);

    /**
     * Closes the WebSocket connection for the given client.
     * <p>
     * This method gracefully closes the WebSocket connection and releases
     * all associated resources. The connection can be re-established later
     * using the connect() method.
     *
     * @param clientId the Dhan client ID whose connection should be closed
     * @throws IllegalArgumentException if clientId is null or empty
     */
    void disconnect(String clientId);

    /**
     * Subscribes to market data for a specific instrument.
     * <p>
     * This method sends a subscription request to the WebSocket server
     * for the given instrument with the specified subscription mode.
     * The subscription will receive real-time updates for the requested data type.
     *
     * @param clientId the Dhan client ID
     * @param request the subscription request containing instrument details and mode
     * @throws IllegalArgumentException if clientId or request is null
     * @throws RuntimeException if subscription request fails
     */
    void subscribe(String clientId, SubscriptionRequest request);

    /**
     * Unsubscribes from market data for a specific instrument.
     * <p>
     * This method sends an unsubscribe request to the WebSocket server
     * for the given instrument token, stopping the flow of market data.
     *
     * @param clientId the Dhan client ID
     * @param instrumentToken the instrument token to unsubscribe from
     * @throws IllegalArgumentException if clientId is null or empty
     * @throws RuntimeException if unsubscribe request fails
     */
    void unsubscribe(String clientId, String instrumentToken);

    /**
     * Checks if a WebSocket connection is active for the given client.
     *
     * @param clientId the Dhan client ID
     * @return true if connected, false otherwise
     * @throws IllegalArgumentException if clientId is null or empty
     */
    boolean isConnected(String clientId);

    /**
     * Initiates a reconnection for the given client with exponential backoff.
     * <p>
     * This method handles connection failures by implementing exponential
     * backoff retry logic. It will attempt to reconnect multiple times
     * with increasing delays between attempts.
     *
     * @param clientId the Dhan client ID to reconnect
     * @throws IllegalArgumentException if clientId is null or empty
     * @throws RuntimeException if reconnection fails after all retry attempts
     */
    void reconnect(String clientId);
}
