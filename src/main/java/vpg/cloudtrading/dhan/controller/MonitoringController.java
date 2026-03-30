package vpg.cloudtrading.dhan.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vpg.cloudtrading.dhan.client.DhanApiClient;
import vpg.cloudtrading.dhan.model.Holding;
import vpg.cloudtrading.dhan.model.Order;
import vpg.cloudtrading.dhan.model.Position;
import vpg.cloudtrading.dhan.model.Trade;
import vpg.cloudtrading.dhan.service.AccountManager;
import vpg.cloudtrading.dhan.service.MarketDataService;
import vpg.cloudtrading.dhan.websocket.WebSocketHandlerImpl;

/**
 * Monitoring controller for viewing client account monitoring data.
 * Protected by Basic Authentication.
 *
 * Endpoints:
 * - GET /api/monitor/{clientId}/orders - Get all orders for a client
 * - GET /api/monitor/{clientId}/positions - Get all positions for a client
 * - GET /api/monitor/{clientId}/holdings - Get all holdings for a client
 * - GET /api/monitor/{clientId}/funds - Get fund limits for a client
 * - GET /api/monitor/{clientId}/trades - Get all trades for a client
 * - GET /api/monitor/{clientId}/market-data/{instrumentToken} - Get latest market data for an instrument
 * - GET /api/monitor/{clientId}/subscriptions - Get all active WebSocket subscriptions for a client
 */
@RestController
@RequestMapping("/api/monitor")
public class MonitoringController {

    private final AccountManager accountManager;
    private final DhanApiClient dhanApiClient;
    private final MarketDataService marketDataService;
    private final WebSocketHandlerImpl webSocketHandler;

    public MonitoringController(AccountManager accountManager, DhanApiClient dhanApiClient, 
                                MarketDataService marketDataService, WebSocketHandlerImpl webSocketHandler) {
        this.accountManager = accountManager;
        this.dhanApiClient = dhanApiClient;
        this.marketDataService = marketDataService;
        this.webSocketHandler = webSocketHandler;
    }

    /**
     * Get all orders for a specific client.
     *
     * @param clientId the Dhan client ID
     * @return List of orders for the client
     */
    @GetMapping("/{clientId}/orders")
    public ResponseEntity<?> getOrders(@PathVariable String clientId) {
        try {
            // Validate clientId
            if (clientId == null || clientId.trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Validation failed", "field", "clientId", "message", "Client ID is required"));
            }

            // Get account context
            var accountContext = accountManager.getAccountContext(clientId);
            if (accountContext == null) {
                return ResponseEntity.notFound().build();
            }

            // Fetch orders from Dhan API
            List<Order> orders = dhanApiClient.getOrders(clientId);
            return ResponseEntity.ok(orders);

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Validation failed", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to retrieve orders", "message", e.getMessage()));
        }
    }

    /**
     * Get all positions for a specific client.
     *
     * @param clientId the Dhan client ID
     * @return List of positions for the client
     */
    @GetMapping("/{clientId}/positions")
    public ResponseEntity<?> getPositions(@PathVariable String clientId) {
        try {
            // Validate clientId
            if (clientId == null || clientId.trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Validation failed", "field", "clientId", "message", "Client ID is required"));
            }

            // Get account context
            var accountContext = accountManager.getAccountContext(clientId);
            if (accountContext == null) {
                return ResponseEntity.notFound().build();
            }

            // Fetch positions from Dhan API
            List<Position> positions = dhanApiClient.getPositions(clientId);
            return ResponseEntity.ok(positions);

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Validation failed", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to retrieve positions", "message", e.getMessage()));
        }
    }

    /**
     * Get all holdings for a specific client.
     *
     * @param clientId the Dhan client ID
     * @return List of holdings for the client
     */
    @GetMapping("/{clientId}/holdings")
    public ResponseEntity<?> getHoldings(@PathVariable String clientId) {
        try {
            // Validate clientId
            if (clientId == null || clientId.trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Validation failed", "field", "clientId", "message", "Client ID is required"));
            }

            // Get account context
            var accountContext = accountManager.getAccountContext(clientId);
            if (accountContext == null) {
                return ResponseEntity.notFound().build();
            }

            // Fetch holdings from Dhan API
            List<Holding> holdings = dhanApiClient.getHoldings(clientId);
            return ResponseEntity.ok(holdings);

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Validation failed", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to retrieve holdings", "message", e.getMessage()));
        }
    }

    /**
     * Get fund limits for a specific client.
     *
     * @param clientId the Dhan client ID
     * @return Fund limit details for the client
     */
    @GetMapping("/{clientId}/funds")
    public ResponseEntity<?> getFunds(@PathVariable String clientId) {
        try {
            // Validate clientId
            if (clientId == null || clientId.trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Validation failed", "field", "clientId", "message", "Client ID is required"));
            }

            // Get account context
            var accountContext = accountManager.getAccountContext(clientId);
            if (accountContext == null) {
                return ResponseEntity.notFound().build();
            }

            // Fetch fund limits from Dhan API
            var fundLimits = dhanApiClient.getFundLimits(clientId);
            return ResponseEntity.ok(fundLimits);

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Validation failed", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to retrieve fund limits", "message", e.getMessage()));
        }
    }

    /**
     * Get all trades for a specific client.
     *
     * @param clientId the Dhan client ID
     * @return List of trades for the client
     */
    @GetMapping("/{clientId}/trades")
    public ResponseEntity<?> getTrades(@PathVariable String clientId) {
        try {
            // Validate clientId
            if (clientId == null || clientId.trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Validation failed", "field", "clientId", "message", "Client ID is required"));
            }

            // Get account context
            var accountContext = accountManager.getAccountContext(clientId);
            if (accountContext == null) {
                return ResponseEntity.notFound().build();
            }

            // Fetch trades from Dhan API
            List<Trade> trades = dhanApiClient.getTrades(clientId);
            return ResponseEntity.ok(trades);

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Validation failed", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to retrieve trades", "message", e.getMessage()));
        }
    }

    /**
     * Get latest market data for a specific instrument.
     * Returns ticker, quote, and depth data if available.
     *
     * @param clientId the Dhan client ID
     * @param instrumentToken the instrument token
     * @return Market data for the instrument (ticker, quote, depth)
     */
    @GetMapping("/{clientId}/market-data/{instrumentToken}")
    public ResponseEntity<?> getMarketData(@PathVariable String clientId, @PathVariable String instrumentToken) {
        try {
            // Validate clientId
            if (clientId == null || clientId.trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Validation failed", "field", "clientId", "message", "Client ID is required"));
            }

            // Validate instrumentToken
            if (instrumentToken == null || instrumentToken.trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Validation failed", "field", "instrumentToken", "message", "Instrument token is required"));
            }

            // Get account context
            var accountContext = accountManager.getAccountContext(clientId);
            if (accountContext == null) {
                return ResponseEntity.notFound().build();
            }

            // Fetch latest market data from cache
            var ticker = marketDataService.getLatestTicker(clientId, instrumentToken);
            var quote = marketDataService.getLatestQuote(clientId, instrumentToken);
            var depth = marketDataService.getLatestDepth(clientId, instrumentToken);

            // Build response with available data
            var response = Map.of(
                    "instrumentToken", instrumentToken,
                    "ticker", ticker != null ? ticker : Map.of(),
                    "quote", quote != null ? quote : Map.of(),
                    "depth", depth != null ? depth : Map.of()
            );

            return ResponseEntity.ok(response);

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Validation failed", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to retrieve market data", "message", e.getMessage()));
        }
    }
    
    /**
     * Get all active WebSocket subscriptions for a specific client.
     *
     * @param clientId the Dhan client ID
     * @return List of active subscriptions with instrument details
     */
    @GetMapping("/{clientId}/subscriptions")
    public ResponseEntity<?> getSubscriptions(@PathVariable String clientId) {
        try {
            // Validate clientId
            if (clientId == null || clientId.trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "Validation failed", "field", "clientId", "message", "Client ID is required"));
            }

            // Get account context
            var accountContext = accountManager.getAccountContext(clientId);
            if (accountContext == null) {
                return ResponseEntity.notFound().build();
            }

            // Get subscriptions from WebSocket handler
            var subscriptions = webSocketHandler.getSubscriptions(clientId);
            
            // Check WebSocket connection status
            boolean isConnected = webSocketHandler.isConnected(clientId);

            // Build response
            var response = Map.of(
                    "clientId", clientId,
                    "connected", isConnected,
                    "subscriptionCount", subscriptions.size(),
                    "subscriptions", subscriptions.values()
            );

            return ResponseEntity.ok(response);

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Validation failed", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to retrieve subscriptions", "message", e.getMessage()));
        }
    }
}
