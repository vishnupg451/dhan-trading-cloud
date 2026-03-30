package vpg.cloudtrading.dhan.websocket;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;
import vpg.cloudtrading.dhan.model.DepthData;
import vpg.cloudtrading.dhan.model.QuoteData;
import vpg.cloudtrading.dhan.model.TickerData;

/**
 * Implementation of WebSocketHandler for managing Dhan WebSocket connections.
 * <p>
 * Features:
 * <ul>
 *   <li>Separate WebSocket connections per client account</li>
 *   <li>Automatic reconnection with exponential backoff (1s, 2s, 4s, 8s, 16s, max 60s)</li>
 *   <li>Subscribe/unsubscribe to market data for instruments</li>
 *   <li>Graceful connection failure handling</li>
 *   <li>Thread-safe connection state management</li>
 * </ul>
 */
@Component
public class WebSocketHandlerImpl implements WebSocketHandler {

    private static final Logger logger = LoggerFactory.getLogger(WebSocketHandlerImpl.class);

    @Value("${dhan.websocket.url:wss://api-feed.dhan.co}")
    private String websocketUrl;

    @Value("${dhan.websocket.depth-20-url:wss://depth-api-feed.dhan.co/twentydepth}")
    private String websocketDepth20Url;

    @Value("${dhan.websocket.version:2}")
    private int websocketVersion;

    @Value("${dhan.websocket.auth-type:2}")
    private int authType;

    // Exponential backoff configuration
    @Value("${dhan.websocket.reconnect.initial-backoff-ms:1000}")
    private long initialBackoffMs;

    @Value("${dhan.websocket.reconnect.max-backoff-ms:60000}")
    private long maxBackoffMs;

    @Value("${dhan.websocket.reconnect.backoff-multiplier:2.0}")
    private double backoffMultiplier;

    // Connection state per client
    private final Map<String, ClientConnection> connections = new ConcurrentHashMap<>();
    
    // Subscription tracking per client (clientId -> instrumentToken -> SubscriptionRequest)
    private final Map<String, Map<String, SubscriptionRequest>> subscriptions = new ConcurrentHashMap<>();

    // Thread pools for reconnection scheduling
    private final ScheduledExecutorService reconnectionScheduler = Executors.newScheduledThreadPool(10);
    private final ExecutorService messageHandlerPool = Executors.newFixedThreadPool(20);

    // WebSocket client configuration
    private final OkHttpClient webSocketClient;

    // Message router for parsing and routing binary messages
    private final WebSocketMessageRouter messageRouter;
    
    // Client registry for retrieving access tokens
    private final vpg.cloudtrading.dhan.service.ClientRegistryService clientRegistryService;

    public WebSocketHandlerImpl(WebSocketMessageRouter messageRouter, 
                                vpg.cloudtrading.dhan.service.ClientRegistryService clientRegistryService) {
        this.messageRouter = messageRouter;
        this.clientRegistryService = clientRegistryService;
        this.webSocketClient = createWebSocketClient();
    }

    /**
     * Creates a configured OkHttpClient for WebSocket connections.
     */
    private OkHttpClient createWebSocketClient() {
        return new OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .pingInterval(30, TimeUnit.SECONDS)  // Keep-alive pings
            .build();
    }

    @Override
    public void connect(String clientId) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("clientId cannot be null or empty");
        }

        logger.info("Connecting WebSocket for client: {}", clientId);

        // Check if already connected
        ClientConnection existingConnection = connections.get(clientId);
        if (existingConnection != null && existingConnection.isConnected()) {
            logger.info("WebSocket already connected for client: {}", clientId);
            return;
        }

        // Create new connection
        ClientConnection connection = new ClientConnection(clientId);
        connections.put(clientId, connection);

        // Start connection
        connection.connect();
    }

    @Override
    public void disconnect(String clientId) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("clientId cannot be null or empty");
        }

        logger.info("Disconnecting WebSocket for client: {}", clientId);

        ClientConnection connection = connections.get(clientId);
        if (connection != null) {
            connection.disconnect();
            connections.remove(clientId);
        }
    }

    @Override
    public void subscribe(String clientId, SubscriptionRequest request) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("clientId cannot be null or empty");
        }
        if (request == null) {
            throw new IllegalArgumentException("subscription request cannot be null");
        }

        ClientConnection connection = connections.get(clientId);
        
        // Require explicit connection first - subscribe should not auto-connect
        if (connection == null || !connection.isConnected()) {
            throw new IllegalStateException("WebSocket not connected for client: " + clientId 
                + ". Call connect first.");
        }
        
        // Handle mode switching for DEPTH_20 (requires different WebSocket URL)
        if (request.getMode() == SubscriptionMode.DEPTH_20 && connection.connectionMode != SubscriptionMode.DEPTH_20) {
            logger.info("Switching to DEPTH_20 connection for client {}", clientId);
            connection.disconnect();
            connection = new ClientConnection(clientId);
            connections.put(clientId, connection);
            connection.connect(SubscriptionMode.DEPTH_20);
            
            if (!connection.waitForConnection(5000)) {
                throw new IllegalStateException("WebSocket DEPTH_20 connection timeout for client: " + clientId);
            }
        } else if (request.getMode() != SubscriptionMode.DEPTH_20 && connection.connectionMode == SubscriptionMode.DEPTH_20) {
            logger.info("Switching from DEPTH_20 to standard connection for client {}", clientId);
            connection.disconnect();
            connection = new ClientConnection(clientId);
            connections.put(clientId, connection);
            connection.connect(request.getMode());
            
            if (!connection.waitForConnection(5000)) {
                throw new IllegalStateException("WebSocket connection timeout for client: " + clientId);
            }
        }

        logger.info("Subscribing to instrument {} for client {} (mode: {}, exchange: {})",
            request.getInstrumentToken(), clientId, request.getMode(), request.getExchangeSegment());

        // Send subscription message to WebSocket
        String subscribeMessage = buildSubscribeMessage(request);
        connection.send(subscribeMessage);
        
        // Track subscription
        subscriptions.computeIfAbsent(clientId, k -> new ConcurrentHashMap<>())
            .put(request.getInstrumentToken(), request);
    }

    @Override
    public void unsubscribe(String clientId, String instrumentToken) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("clientId cannot be null or empty");
        }
        if (instrumentToken == null || instrumentToken.trim().isEmpty()) {
            throw new IllegalArgumentException("instrumentToken cannot be null or empty");
        }

        ClientConnection connection = connections.get(clientId);
        if (connection == null || !connection.isConnected()) {
            throw new IllegalStateException("WebSocket not connected for client: " + clientId);
        }

        logger.info("Unsubscribing from instrument {} for client {}", instrumentToken, clientId);

        // Send unsubscribe message to WebSocket
        String unsubscribeMessage = buildUnsubscribeMessage(instrumentToken);
        connection.send(unsubscribeMessage);
        
        // Remove from subscription tracking
        Map<String, SubscriptionRequest> clientSubscriptions = subscriptions.get(clientId);
        if (clientSubscriptions != null) {
            clientSubscriptions.remove(instrumentToken);
        }
    }

    @Override
    public boolean isConnected(String clientId) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("clientId cannot be null or empty");
        }

        ClientConnection connection = connections.get(clientId);
        return connection != null && connection.isConnected();
    }

    @Override
    public void reconnect(String clientId) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("clientId cannot be null or empty");
        }

        logger.info("Initiating reconnection for client: {}", clientId);

        ClientConnection connection = connections.get(clientId);
        if (connection != null) {
            connection.scheduleReconnect();
        } else {
            logger.warn("No connection found for client: {} during reconnection", clientId);
            // Try to create a new connection
            connect(clientId);
        }
    }
    
    /**
     * Gets all active subscriptions for a client.
     *
     * @param clientId the Dhan client ID
     * @return Map of instrumentToken to SubscriptionRequest
     * @throws IllegalArgumentException if clientId is null or empty
     */
    public Map<String, SubscriptionRequest> getSubscriptions(String clientId) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("clientId cannot be null or empty");
        }
        
        Map<String, SubscriptionRequest> clientSubscriptions = subscriptions.get(clientId);
        return clientSubscriptions != null ? new ConcurrentHashMap<>(clientSubscriptions) : new ConcurrentHashMap<>();
    }

    /**
     * Builds the subscription message for the WebSocket.
     * Format: {"RequestCode":15,"InstrumentCount":1,"InstrumentList":[{"ExchangeSegment":"NSE_EQ","SecurityId":"1333"}]}
     * RequestCode: 15=Ticker, 17=Quote, 21=Full (5-level depth)
     */
    private String buildSubscribeMessage(SubscriptionRequest request) {
        int requestCode = getRequestCodeForMode(request.getMode());
        
        return String.format(
            "{\"RequestCode\":%d,\"InstrumentCount\":1,\"InstrumentList\":[{\"ExchangeSegment\":\"%s\",\"SecurityId\":\"%s\"}]}",
            requestCode,
            request.getExchangeSegment(),
            request.getInstrumentToken()
        );
    }
    
    /**
     * Maps subscription mode to Dhan RequestCode.
     */
    private int getRequestCodeForMode(SubscriptionMode mode) {
        return switch (mode) {
            case TICKER -> 15;
            case QUOTE -> 17;
            case DEPTH_5 -> 21;   // Full Packet (5-level depth)
            case DEPTH_20 -> 23;  // Full Market Depth (20-level depth)
        };
    }

    /**
     * Builds the unsubscribe message for the WebSocket.
     * Format: {"RequestCode":12}
     * Note: Dhan doesn't support unsubscribing individual instruments - only full disconnect
     */
    private String buildUnsubscribeMessage(String instrumentToken) {
        // Dhan only supports disconnecting entire connection (RequestCode 12)
        // No per-instrument unsubscribe available
        logger.warn("Dhan API does not support per-instrument unsubscribe. Use disconnect to close connection.");
        return "{\"RequestCode\":12}";
    }

    /**
     * ClientConnection manages a single WebSocket connection for a client.
     */
    private class ClientConnection {

        private final String clientId;
        private final Object connectLock = new Object();
        private SubscriptionMode connectionMode; // Track the mode for this connection
        
        // Buffer for reassembling fragmented packets
        private byte[] packetBuffer = null;
        private int bufferOffset = 0;
        private int expectedPacketLength = 0;

        private WebSocket webSocket;
        private volatile boolean connected = false;
        private volatile boolean intentionalDisconnect = false; // Track if disconnect was intentional
        private volatile int reconnectAttempts = 0;
        private volatile long currentBackoffMs;

        public ClientConnection(String clientId) {
            this.clientId = clientId;
            this.currentBackoffMs = initialBackoffMs;
        }
        
        /**
         * Waits for the connection to be established.
         * @param timeoutMs Maximum time to wait in milliseconds
         * @return true if connected, false if timeout
         */
        public boolean waitForConnection(long timeoutMs) {
            long startTime = System.currentTimeMillis();
            while (!connected && (System.currentTimeMillis() - startTime) < timeoutMs) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
            return connected;
        }

        /**
         * Establishes the WebSocket connection.
         * Uses appropriate URL based on subscription mode.
         */
        public void connect() {
            connect(null);
        }

        /**
         * Establishes the WebSocket connection with specific subscription mode.
         * @param mode The subscription mode (null for default connection)
         */
        public void connect(SubscriptionMode mode) {
            synchronized (connectLock) {
                if (connected && (mode == null || mode == connectionMode)) {
                    return;
                }

                // If mode changed, disconnect first
                if (connected && mode != null && mode != connectionMode) {
                    logger.info("Subscription mode changed from {} to {} for client {}, reconnecting", 
                        connectionMode, mode, clientId);
                    disconnect();
                }

                this.connectionMode = mode;
                
                logger.info("Creating WebSocket connection for client: {} (mode: {})", clientId, mode);

                // Build WebSocket URL with query parameters as per Dhan API spec
                String accessToken = getClientAccessToken();
                
                // Use different URL for DEPTH_20
                String baseUrl = (mode == SubscriptionMode.DEPTH_20) ? websocketDepth20Url : websocketUrl;
                
                // DEPTH_20 uses simpler URL format (no version parameter)
                String wsUrl;
                if (mode == SubscriptionMode.DEPTH_20) {
                    wsUrl = String.format("%s?token=%s&clientId=%s&authType=%d",
                        baseUrl, accessToken, clientId, authType);
                } else {
                    wsUrl = String.format("%s?version=%d&token=%s&clientId=%s&authType=%d",
                        baseUrl, websocketVersion, accessToken, clientId, authType);
                }
                
                logger.debug("Connecting to WebSocket URL: {}", wsUrl.replaceAll("token=[^&]+", "token=***"));

                Request request = new Request.Builder()
                    .url(wsUrl)
                    .build();

                webSocket = webSocketClient.newWebSocket(request, new WebSocketListener() {
                    @Override
                    public void onOpen(WebSocket webSocket, Response response) {
                        logger.info("WebSocket opened for client: {}", clientId);
                        connected = true;
                        intentionalDisconnect = false; // Reset flag on successful connection
                        reconnectAttempts = 0;
                        currentBackoffMs = initialBackoffMs;

                        // Send authentication message only for standard connection
                        // DEPTH_20 authenticates via query parameters only
                        if (connectionMode != SubscriptionMode.DEPTH_20) {
                            sendAuthenticationMessage();
                        }
                    }

                    @Override
                    public void onMessage(WebSocket webSocket, String text) {
                        messageHandlerPool.execute(() -> handleWebSocketMessage(text));
                    }

                    @Override
                    public void onMessage(WebSocket webSocket, ByteString bytes) {
                        messageHandlerPool.execute(() -> handleWebSocketBinaryMessage(bytes));
                    }

                    @Override
                    public void onClosing(WebSocket webSocket, int code, String reason) {
                        logger.info("WebSocket closing for client {}: {} ({})", clientId, reason, code);
                        webSocket.close(code, reason);
                    }

                    @Override
                    public void onClosed(WebSocket webSocket, int code, String reason) {
                        logger.info("WebSocket closed for client {}: {} ({})", clientId, reason, code);
                        connected = false;
                        
                        // Only reconnect if this was NOT an intentional disconnect
                        if (!intentionalDisconnect) {
                            handleConnectionFailure("WebSocket closed: " + reason);
                        } else {
                            logger.info("Intentional disconnect - not reconnecting for client {}", clientId);
                        }
                    }

                    @Override
                    public void onFailure(WebSocket webSocket, Throwable t, Response response) {
                        logger.error("WebSocket failure for client: {}", clientId, t);
                        connected = false;
                        handleConnectionFailure("WebSocket failure: " + t.getMessage());
                    }
                });
            }
        }

        /**
         * Disconnects the WebSocket connection.
         */
        public void disconnect() {
            synchronized (connectLock) {
                intentionalDisconnect = true; // Mark as intentional disconnect
                if (webSocket != null) {
                    logger.info("Closing WebSocket for client: {}", clientId);
                    webSocket.close(1000, "Normal closure");
                    webSocket = null;
                }
                connected = false;
                reconnectAttempts = 0;
                currentBackoffMs = initialBackoffMs;
            }
        }

        /**
         * Sends a text message over the WebSocket.
         */
        public void send(String message) {
            if (webSocket != null && connected) {
                webSocket.send(message);
            } else {
                logger.warn("Cannot send message - WebSocket not connected for client: {}", clientId);
            }
        }

        /**
         * Handles incoming WebSocket text messages.
         */
        private void handleWebSocketMessage(String message) {
            logger.debug("Received WebSocket message for client {}: {}", clientId, message);
            // TODO: Parse and route messages to MarketDataService
        }

        /**
         * Handles incoming WebSocket binary messages.
         * Buffers and reassembles fragmented packets (especially for DEPTH_20).
         */
        private void handleWebSocketBinaryMessage(ByteString bytes) {
            if (bytes == null || bytes.size() == 0) {
                logger.warn("Invalid binary message: null or empty");
                return;
            }

            byte[] incomingData = bytes.toByteArray();
            logger.debug("Received WebSocket binary message for client {} ({} bytes)", 
                clientId, incomingData.length);

            int offset = 0;
            
            while (offset < incomingData.length) {
                // If we're not currently buffering, check if this is a new packet
                if (packetBuffer == null) {
                    // Need at least 3 bytes to detect header format
                    if (offset + 3 > incomingData.length) {
                        logger.warn("Insufficient data for header at offset {}", offset);
                        break;
                    }
                    
                    // Detect header format based on connection mode:
                    // DEPTH_20 (12-byte header): bytes 0-1 = length, byte 2 = code (41 or 51)
                    // Standard (8-byte header): byte 0 = code, bytes 1-2 = length
                    if (connectionMode == SubscriptionMode.DEPTH_20) {
                        // DEPTH_20: length at bytes 0-1
                        expectedPacketLength = ((incomingData[offset] & 0xFF) | 
                                               ((incomingData[offset + 1] & 0xFF) << 8));
                    } else {
                        // Standard: length at bytes 1-2
                        expectedPacketLength = ((incomingData[offset + 1] & 0xFF) | 
                                               ((incomingData[offset + 2] & 0xFF) << 8));
                    }
                    
                    // Check if we have the complete packet in this frame
                    if (offset + expectedPacketLength <= incomingData.length) {
                        // Complete packet in this frame - process directly
                        byte[] packet = new byte[expectedPacketLength];
                        System.arraycopy(incomingData, offset, packet, 0, expectedPacketLength);
                        processPacket(packet);
                        offset += expectedPacketLength;
                    } else {
                        // Incomplete packet - start buffering
                        packetBuffer = new byte[expectedPacketLength];
                        bufferOffset = 0;
                        int bytesToCopy = incomingData.length - offset;
                        System.arraycopy(incomingData, offset, packetBuffer, bufferOffset, bytesToCopy);
                        bufferOffset += bytesToCopy;
                        logger.debug("Started buffering packet: expected {} bytes, received {} bytes", 
                            expectedPacketLength, bufferOffset);
                        break; // Wait for more data
                    }
                } else {
                    // Continue buffering
                    int remainingBytes = expectedPacketLength - bufferOffset;
                    int bytesToCopy = Math.min(remainingBytes, incomingData.length - offset);
                    System.arraycopy(incomingData, offset, packetBuffer, bufferOffset, bytesToCopy);
                    bufferOffset += bytesToCopy;
                    offset += bytesToCopy;
                    
                    logger.debug("Buffering packet: {}/{} bytes received", bufferOffset, expectedPacketLength);
                    
                    // Check if packet is complete
                    if (bufferOffset >= expectedPacketLength) {
                        processPacket(packetBuffer);
                        // Reset buffer
                        packetBuffer = null;
                        bufferOffset = 0;
                        expectedPacketLength = 0;
                    }
                }
            }
        }
        
        /**
         * Process a complete packet.
         */
        private void processPacket(byte[] packet) {
            // Skip validation for DEPTH_20 packets (12-byte header)
            // Check if this might be a DEPTH_20 packet
            boolean skipValidation = false;
            if (packet.length >= 12) {
                // Check byte 2 (0-indexed) for DEPTH_20 codes (41 or 51)
                byte possibleCode = packet[2];
                if (possibleCode == 41 || possibleCode == 51) {
                    skipValidation = true;
                }
            }
            
            if (!skipValidation && !messageRouter.validateHeader(packet)) {
                logger.warn("Header validation failed for packet from client {}", clientId);
                return;
            }
            
            Object parsedData = messageRouter.route(packet);
            if (parsedData != null) {
                logger.debug("Parsed data for client {}: {}", clientId, parsedData.getClass().getSimpleName());
                routeToMarketDataService(parsedData);
            } else {
                logger.debug("No data parsed from packet for client {}", clientId);
            }
        }

        /**
         * Routes parsed data to MarketDataService.
         * TODO: Implement MarketDataService integration
         */
        private void routeToMarketDataService(Object parsedData) {
            if (parsedData instanceof TickerData tickerData) {
                logger.debug("Routing ticker data for client {}: instrument={}, LTP={}", 
                    clientId, tickerData.instrumentToken(), tickerData.ltp());
                // TODO: Call marketDataService.processTickerData(clientId, tickerData);
            } else if (parsedData instanceof QuoteData quoteData) {
                logger.debug("Routing quote data for client {}: instrument={}, LTP={}", 
                    clientId, quoteData.instrumentToken(), quoteData.ltp());
                // TODO: Call marketDataService.processQuoteData(clientId, quoteData);
            } else if (parsedData instanceof DepthData depthData) {
                logger.debug("Routing depth data for client {}: instrument={}, bids={}, asks={}", 
                    clientId, depthData.instrumentToken(), 
                    depthData.bids() != null ? depthData.bids().size() : 0,
                    depthData.asks() != null ? depthData.asks().size() : 0);
                // TODO: Call marketDataService.processDepthData(clientId, depthData);
            } else {
                logger.warn("Unknown parsed data type: {}", 
                    parsedData != null ? parsedData.getClass().getName() : "null");
            }
        }

        /**
         * Sends authentication message after WebSocket connection is established.
         */
        private void sendAuthenticationMessage() {
            // Dhan WebSocket authentication format:
            // {"action":"authenticate","accessToken":"<token>","clientId":"<clientId>"}
            String accessToken = getClientAccessToken();
            String authMessage = "{\"action\":\"authenticate\",\"accessToken\":\"" + accessToken +
                "\",\"clientId\":\"" + clientId + "\"}";
            send(authMessage);
        }

        /**
         * Handles connection failures and initiates reconnection with exponential backoff.
         */
        private void handleConnectionFailure(String reason) {
            logger.warn("Connection failed for client {}: {}", clientId, reason);

            // Schedule reconnection with exponential backoff
            scheduleReconnect();
        }

        /**
         * Schedules reconnection with exponential backoff.
         */
        public void scheduleReconnect() {
            synchronized (connectLock) {
                if (reconnectAttempts >= 6) {
                    logger.error("Max reconnection attempts reached for client: {}", clientId);
                    reconnectAttempts = 0;
                    currentBackoffMs = initialBackoffMs;
                    return;
                }

                long delay = currentBackoffMs;
                logger.info("Scheduling reconnection for client {} in {} ms (attempt {}/6)",
                    clientId, delay, reconnectAttempts + 1);

                reconnectionScheduler.schedule(() -> {
                    logger.info("Attempting reconnection for client {} (attempt {}/6)",
                        clientId, reconnectAttempts + 1);
                    // Preserve connection mode during reconnection
                    connect(connectionMode);
                    reconnectAttempts++;
                    currentBackoffMs = Math.min((long) (currentBackoffMs * backoffMultiplier), maxBackoffMs);
                }, delay, TimeUnit.MILLISECONDS);
            }
        }

        /**
         * Checks if the connection is active.
         */
        public boolean isConnected() {
            return connected;
        }

        /**
         * Gets the access token for this client from configuration.
         */
        private String getClientAccessToken() {
            var clientConfig = clientRegistryService.getClient(clientId);
            if (clientConfig == null || clientConfig.getAccessToken() == null) {
                logger.error("Client not found or has no access token: {}", clientId);
                throw new IllegalStateException("No access token available for client: " + clientId);
            }
            return clientConfig.getAccessToken();
        }
    }

    /**
     * Shuts down the WebSocket handler and releases resources.
     */
    public void shutdown() {
        logger.info("Shutting down WebSocket handler");

        // Disconnect all connections
        connections.values().forEach(ClientConnection::disconnect);
        connections.clear();

        // Shutdown thread pools
        reconnectionScheduler.shutdown();
        messageHandlerPool.shutdown();

        try {
            if (!reconnectionScheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                reconnectionScheduler.shutdownNow();
            }
            if (!messageHandlerPool.awaitTermination(5, TimeUnit.SECONDS)) {
                messageHandlerPool.shutdownNow();
            }
        } catch (InterruptedException e) {
            logger.error("Error shutting down WebSocket handler", e);
            Thread.currentThread().interrupt();
        }
    }
}
