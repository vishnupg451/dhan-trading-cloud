package vpg.cloudtrading.dhan.websocket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Handler for WebSocket messages that routes to appropriate parser.
 * This is a simplified interface - actual implementation is in WebSocketHandlerImpl.
 */
@Component
public class WebSocketMessageHandler {
    
    private static final Logger logger = LoggerFactory.getLogger(WebSocketMessageHandler.class);
    
    private final WebSocketMessageRouter router;
    
    public WebSocketMessageHandler(WebSocketMessageRouter router) {
        this.router = router;
    }
    
    /**
     * Handle binary message from WebSocket.
     * @param clientId Client ID for logging context
     * @param rawMessage Binary message from Dhan
     * @return Parsed data object or null if invalid
     */
    public Object handleBinaryMessage(String clientId, byte[] rawMessage) {
        logger.debug("Handling binary message for client {}", clientId);
        
        Object result = router.route(rawMessage);
        
        if (result == null) {
            logger.debug("No data parsed for client {}", clientId);
        } else {
            logger.debug("Parsed data for client {}: {}", clientId, result.getClass().getSimpleName());
        }
        
        return result;
    }
    
    /**
     * Validate message header before processing.
     * @param rawMessage Binary message to validate
     * @return true if header is valid
     */
    public boolean validateHeader(byte[] rawMessage) {
        return router.validateHeader(rawMessage);
    }
}
