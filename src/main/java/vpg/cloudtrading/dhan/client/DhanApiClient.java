package vpg.cloudtrading.dhan.client;

import java.util.List;

import vpg.cloudtrading.dhan.model.FundLimit;
import vpg.cloudtrading.dhan.model.HistoricalCandleResponse;
import vpg.cloudtrading.dhan.model.Holding;
import vpg.cloudtrading.dhan.model.IpFlag;
import vpg.cloudtrading.dhan.model.IpRegistrationResponse;
import vpg.cloudtrading.dhan.model.ModifyOrderRequest;
import vpg.cloudtrading.dhan.model.Order;
import vpg.cloudtrading.dhan.model.OrderRequest;
import vpg.cloudtrading.dhan.model.OrderResponse;
import vpg.cloudtrading.dhan.model.Position;
import vpg.cloudtrading.dhan.model.RegisteredIpInfo;
import vpg.cloudtrading.dhan.model.TokenRenewalResponse;
import vpg.cloudtrading.dhan.model.Trade;
import vpg.cloudtrading.dhan.model.UserProfile;

/**
 * Interface for Dhan REST API operations.
 * 
 * This client handles all HTTP-based interactions with the Dhan trading API,
 * including order management, position tracking, holdings, and fund information.
 * 
 * All methods require a valid access token and client ID. Rate limiting is
 * enforced per client account according to Dhan API specifications.
 * 
 * @see <a href="https://api.dhan.co">Dhan API Documentation</a>
 */
public interface DhanApiClient {
    
    // ========== Order Operations ==========
    
    /**
     * Place a new order on the exchange.
     * 
     * @param clientId the Dhan client ID
     * @param request the order placement request
     * @return the order response containing order ID and status
     * @throws DhanApiException if the order placement fails
     */
    OrderResponse placeOrder(String clientId, OrderRequest request);
    
    /**
     * Modify an existing pending order.
     * 
     * Maximum 25 modifications allowed per order.
     * 
     * @param clientId the Dhan client ID
     * @param orderId the order ID to modify
     * @param request the order modification request
     * @return the order response with updated status
     * @throws DhanApiException if the modification fails
     */
    OrderResponse modifyOrder(String clientId, String orderId, ModifyOrderRequest request);
    
    /**
     * Cancel a pending order.
     * 
     * @param clientId the Dhan client ID
     * @param orderId the order ID to cancel
     * @return the order response with cancellation status
     * @throws DhanApiException if the cancellation fails
     */
    OrderResponse cancelOrder(String clientId, String orderId);
    
    /**
     * Retrieve all orders for the current trading day.
     * 
     * @param clientId the Dhan client ID
     * @return list of all orders with their current status
     * @throws DhanApiException if retrieval fails
     */
    List<Order> getOrders(String clientId);
    
    /**
     * Retrieve a specific order by its ID.
     * 
     * @param clientId the Dhan client ID
     * @param orderId the order ID to retrieve
     * @return the order details
     * @throws DhanApiException if retrieval fails
     */
    Order getOrderById(String clientId, String orderId);
    
    /**
     * Retrieve an order by correlation ID.
     * 
     * Useful when order ID is lost due to network issues.
     * 
     * @param clientId the Dhan client ID
     * @param correlationId the user-provided correlation ID
     * @return the order details
     * @throws DhanApiException if retrieval fails
     */
    Order getOrderByCorrelationId(String clientId, String correlationId);
    
    // ========== Position Operations ==========
    
    /**
     * Retrieve all open positions for the client.
     * 
     * @param clientId the Dhan client ID
     * @return list of open positions
     * @throws DhanApiException if retrieval fails
     */
    List<Position> getPositions(String clientId);
    
    // ========== Holdings Operations ==========
    
    /**
     * Retrieve all holdings (delivery positions) for the client.
     * 
     * @param clientId the Dhan client ID
     * @return list of holdings
     * @throws DhanApiException if retrieval fails
     */
    List<Holding> getHoldings(String clientId);
    
    // ========== Fund Operations ==========
    
    /**
     * Retrieve fund limits and margin information.
     * 
     * @param clientId the Dhan client ID
     * @return fund limit details
     * @throws DhanApiException if retrieval fails
     */
    FundLimit getFundLimits(String clientId);
    
    // ========== Trade Operations ==========
    
    /**
     * Retrieve all trades executed for the current trading day.
     * 
     * @param clientId the Dhan client ID
     * @return list of executed trades
     * @throws DhanApiException if retrieval fails
     */
    List<Trade> getTrades(String clientId);
    
    /**
     * Retrieve trades for a specific order.
     * 
     * @param clientId the Dhan client ID
     * @param orderId the order ID
     * @return list of trades for the order
     * @throws DhanApiException if retrieval fails
     */
    List<Trade> getTradesByOrderId(String clientId, String orderId);
    
    // ========== Profile Operations ==========
    
    /**
     * Retrieve user profile and token validity information.
     * 
     * Useful for validating access tokens and checking account setup.
     * 
     * @param clientId the Dhan client ID
     * @return user profile details
     * @throws DhanApiException if retrieval fails
     */
    UserProfile getUserProfile(String clientId);
    
    // ========== Static IP Management ==========
    
    /**
     * Set or register a static IP address with Dhan.
     * 
     * Once set, the IP cannot be modified for 7 days.
     * 
     * @param clientId the Dhan client ID
     * @param ip the static IP address (IPv4 or IPv6)
     * @param ipFlag PRIMARY or SECONDARY
     * @return the IP registration response
     * @throws DhanApiException if registration fails
     */
    IpRegistrationResponse setStaticIp(String clientId, String ip, IpFlag ipFlag);
    
    /**
     * Modify an existing static IP address.
     * 
     * Can only be used after 7 days from last modification.
     * 
     * @param clientId the Dhan client ID
     * @param ip the new static IP address (IPv4 or IPv6)
     * @param ipFlag PRIMARY or SECONDARY
     * @return the IP modification response
     * @throws DhanApiException if modification fails
     */
    IpRegistrationResponse modifyStaticIp(String clientId, String ip, IpFlag ipFlag);
    
    /**
     * Retrieve currently registered static IP addresses.
     * 
     * @param clientId the Dhan client ID
     * @return the registered IP addresses and modification dates
     * @throws DhanApiException if retrieval fails
     */
    RegisteredIpInfo getRegisteredIps(String clientId);
    
    // ========== Token Management ==========
    
    /**
     * Renew an existing access token for another 24 hours.
     * 
     * Only works for tokens generated from Dhan Web (not TOTP-generated tokens).
     * 
     * @param clientId the Dhan client ID
     * @param currentToken the current access token
     * @return the new access token
     * @throws DhanApiException if renewal fails
     */
    TokenRenewalResponse renewToken(String clientId, String currentToken);

    // ========== Historical Data Operations ==========

    /**
     * Retrieve daily OHLCV candle data for a security.
     * Data available back to the date of inception.
     *
     * @param clientId the Dhan client ID
     * @param securityId exchange standard security ID
     * @param exchangeSegment exchange segment (NSE_EQ, MCX_COMM, etc.)
     * @param instrument instrument type (EQUITY, FUTIDX, etc.)
     * @param expiryCode expiry code for derivatives (0 for equity)
     * @param fromDate start date (YYYY-MM-DD)
     * @param toDate end date non-inclusive (YYYY-MM-DD)
     * @return historical candle data as parallel arrays
     */
    HistoricalCandleResponse getHistoricalDaily(String clientId, String securityId,
            String exchangeSegment, String instrument, int expiryCode,
            String fromDate, String toDate);

    /**
     * Retrieve intraday OHLCV candle data for a security.
     * Max 90 days per request. Data available for last 5 years.
     *
     * @param clientId the Dhan client ID
     * @param securityId exchange standard security ID
     * @param exchangeSegment exchange segment (NSE_EQ, MCX_COMM, etc.)
     * @param instrument instrument type (EQUITY, FUTIDX, etc.)
     * @param interval minute interval: 1, 5, 15, 25, or 60
     * @param fromDate start datetime (YYYY-MM-DD HH:mm:ss)
     * @param toDate end datetime (YYYY-MM-DD HH:mm:ss)
     * @return historical candle data as parallel arrays
     */
    HistoricalCandleResponse getHistoricalIntraday(String clientId, String securityId,
            String exchangeSegment, String instrument, String interval,
            String fromDate, String toDate);
}
