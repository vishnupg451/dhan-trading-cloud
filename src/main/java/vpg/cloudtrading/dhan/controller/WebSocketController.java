package vpg.cloudtrading.dhan.controller;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vpg.cloudtrading.dhan.websocket.SubscriptionMode;
import vpg.cloudtrading.dhan.websocket.SubscriptionRequest;
import vpg.cloudtrading.dhan.websocket.WebSocketHandler;

/**
 * REST controller for WebSocket connection and subscription management.
 * Provides endpoints for manual testing and control of WebSocket connections.
 */
@RestController
@RequestMapping("/api/websocket")
public class WebSocketController {
    
    private static final Logger logger = LoggerFactory.getLogger(WebSocketController.class);
    
    private final WebSocketHandler webSocketHandler;
    
    public WebSocketController(WebSocketHandler webSocketHandler) {
        this.webSocketHandler = webSocketHandler;
    }
    
    /**
     * Connect WebSocket for a client.
     * 
     * @param clientId the client ID
     * @return operation result
     */
    @PostMapping("/{clientId}/connect")
    public ResponseEntity<?> connect(@PathVariable String clientId) {
        logger.info("Connecting WebSocket for client: {}", clientId);
        
        try {
            webSocketHandler.connect(clientId);
            
            return ResponseEntity.ok(Map.of(
                "message", "WebSocket connected successfully",
                "clientId", clientId,
                "connected", webSocketHandler.isConnected(clientId)
            ));
            
        } catch (Exception e) {
            logger.error("Failed to connect WebSocket for client {}: {}", clientId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "Failed to connect WebSocket: " + e.getMessage()));
        }
    }
    
    /**
     * Disconnect WebSocket for a client.
     * 
     * @param clientId the client ID
     * @return operation result
     */
    @PostMapping("/{clientId}/disconnect")
    public ResponseEntity<?> disconnect(@PathVariable String clientId) {
        logger.info("Disconnecting WebSocket for client: {}", clientId);
        
        try {
            webSocketHandler.disconnect(clientId);
            
            return ResponseEntity.ok(Map.of(
                "message", "WebSocket disconnected successfully",
                "clientId", clientId,
                "connected", webSocketHandler.isConnected(clientId)
            ));
            
        } catch (Exception e) {
            logger.error("Failed to disconnect WebSocket for client {}: {}", clientId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "Failed to disconnect WebSocket: " + e.getMessage()));
        }
    }
    
    /**
     * Subscribe to market data for an instrument.
     * 
     * @param clientId the client ID
     * @param request the subscription request
     * @return operation result
     */
    @PostMapping("/{clientId}/subscribe")
    public ResponseEntity<?> subscribe(
            @PathVariable String clientId,
            @RequestBody SubscribeRequest request) {
        
        logger.info("Subscribing to instrument {} for client {} (mode: {})", 
            request.getInstrumentToken(), clientId, request.getMode());
        
        try {
            // Validate mode
            SubscriptionMode mode;
            try {
                mode = SubscriptionMode.valueOf(request.getMode().toUpperCase());
            } catch (IllegalArgumentException e) {
                return ResponseEntity.badRequest()
                    .body(Map.of("error", "Invalid subscription mode. Valid modes: TICKER, QUOTE, DEPTH_5, DEPTH_20"));
            }
            
            // Create subscription request
            SubscriptionRequest subscriptionRequest = new SubscriptionRequest();
            subscriptionRequest.setInstrumentToken(request.getInstrumentToken());
            subscriptionRequest.setMode(mode);
            subscriptionRequest.setExchangeSegment(request.getExchangeSegment());
            
            // Subscribe
            webSocketHandler.subscribe(clientId, subscriptionRequest);
            
            return ResponseEntity.ok(Map.of(
                "message", "Subscribed successfully",
                "clientId", clientId,
                "instrumentToken", request.getInstrumentToken(),
                "mode", mode.toString(),
                "exchangeSegment", request.getExchangeSegment()
            ));
            
        } catch (IllegalStateException e) {
            logger.warn("WebSocket not connected for client {}: {}", clientId, e.getMessage());
            return ResponseEntity.status(HttpStatus.PRECONDITION_FAILED)
                .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Failed to subscribe for client {}: {}", clientId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "Failed to subscribe: " + e.getMessage()));
        }
    }
    
    /**
     * Unsubscribe from market data for an instrument.
     * 
     * @param clientId the client ID
     * @param instrumentToken the instrument token
     * @return operation result
     */
    @DeleteMapping("/{clientId}/subscribe/{instrumentToken}")
    public ResponseEntity<?> unsubscribe(
            @PathVariable String clientId,
            @PathVariable String instrumentToken) {
        
        logger.info("Unsubscribing from instrument {} for client {}", instrumentToken, clientId);
        
        try {
            webSocketHandler.unsubscribe(clientId, instrumentToken);
            
            return ResponseEntity.ok(Map.of(
                "message", "Unsubscribed successfully",
                "clientId", clientId,
                "instrumentToken", instrumentToken
            ));
            
        } catch (IllegalStateException e) {
            logger.warn("WebSocket not connected for client {}: {}", clientId, e.getMessage());
            return ResponseEntity.status(HttpStatus.PRECONDITION_FAILED)
                .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Failed to unsubscribe for client {}: {}", clientId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "Failed to unsubscribe: " + e.getMessage()));
        }
    }
    
    /**
     * DTO for subscription request.
     */
    public static class SubscribeRequest {
        private String instrumentToken;
        private String mode;
        private String exchangeSegment;
        
        public String getInstrumentToken() {
            return instrumentToken;
        }
        
        public void setInstrumentToken(String instrumentToken) {
            this.instrumentToken = instrumentToken;
        }
        
        public String getMode() {
            return mode;
        }
        
        public void setMode(String mode) {
            this.mode = mode;
        }
        
        public String getExchangeSegment() {
            return exchangeSegment;
        }
        
        public void setExchangeSegment(String exchangeSegment) {
            this.exchangeSegment = exchangeSegment;
        }
    }
}
