package vpg.cloudtrading.dhan.websocket;

/**
 * Represents the subscription mode for WebSocket market data streams.
 * Each mode determines the type and depth of market data received.
 */
public enum SubscriptionMode {

    /**
     * Ticker mode - receives basic price and volume updates.
     * Provides last traded price, quantity, and time.
     */
    TICKER,

    /**
     * Quote mode - receives comprehensive quote information.
     * Includes bid/ask prices, quantities, and market depth.
     */
    QUOTE,

    /**
     * Depth mode with 5 levels - receives top 5 bid/ask levels.
     * Provides detailed market depth for better price analysis.
     */
    DEPTH_5,

    /**
     * Depth mode with 20 levels - receives top 20 bid/ask levels.
     * Provides comprehensive market depth for advanced analysis.
     */
    DEPTH_20
}
