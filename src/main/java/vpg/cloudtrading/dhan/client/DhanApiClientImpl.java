package vpg.cloudtrading.dhan.client;

import io.github.resilience4j.ratelimiter.RateLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import vpg.cloudtrading.dhan.model.*;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/**
 * Implementation of DhanApiClient with programmatic retry and rate limiting.
 * 
 * Features:
 * - Rate limiting: evenly-spaced permits (1 per 100ms = 10/sec) to prevent burst 429s
 * - Programmatic retry with exponential backoff (skips 4xx client errors like 429)
 * - IPv6 proxy configuration for static IP routing
 * - Request/response logging for audit trail
 */
public class DhanApiClientImpl implements DhanApiClient {
    
    private static final Logger logger = LoggerFactory.getLogger(DhanApiClientImpl.class);
    
    private final RestTemplate restTemplate;
    private final String apiBaseUrl;
    private final int maxAttempts;
    private final RateLimiter orderRateLimiter;
    private final RateLimiter dataRateLimiter;
    
    public DhanApiClientImpl(RestTemplate restTemplate, String apiBaseUrl, int maxAttempts,
                             RateLimiter orderRateLimiter, RateLimiter dataRateLimiter) {
        this.restTemplate = restTemplate;
        this.apiBaseUrl = apiBaseUrl;
        this.maxAttempts = maxAttempts;
        this.orderRateLimiter = orderRateLimiter;
        this.dataRateLimiter = dataRateLimiter;
    }

    // ========== Retry Helper ==========
    
    /**
     * Executes a supplier with retry logic and exponential backoff.
     * Retries on: SocketTimeoutException, ConnectException, HttpServerErrorException, ResourceAccessException.
     * Does NOT retry on HttpClientErrorException (4xx errors like 429 Too Many Requests).
     */
    private <T> T executeWithRetry(String operationName, Supplier<T> operation, Supplier<T> fallback) {
        int attempt = 0;
        long waitMs = 1000;
        
        while (true) {
            attempt++;
            try {
                return operation.get();
            } catch (HttpClientErrorException e) {
                // Never retry 4xx errors (includes 429 Too Many Requests)
                logger.warn("{} failed with client error (no retry): {} {}", 
                    operationName, e.getStatusCode(), e.getMessage());
                return fallback.get();
            } catch (Exception e) {
                boolean retryable = isRetryable(e);
                if (!retryable || attempt >= maxAttempts) {
                    logger.error("{} failed after {} attempt(s): {}", operationName, attempt, e.getMessage());
                    return fallback.get();
                }
                logger.warn("{} attempt {}/{} failed ({}), retrying in {}ms...", 
                    operationName, attempt, maxAttempts, e.getMessage(), waitMs);
                try {
                    Thread.sleep(waitMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return fallback.get();
                }
                waitMs = Math.min(waitMs * 2, 60000);
            }
        }
    }
    
    private boolean isRetryable(Throwable t) {
        Throwable cause = t.getCause() != null ? t.getCause() : t;
        return cause instanceof SocketTimeoutException
            || cause instanceof ConnectException
            || t instanceof HttpServerErrorException
            || t instanceof ResourceAccessException;
    }

    // ========== Order Operations ==========
    
    @Override
    public OrderResponse placeOrder(String clientId, OrderRequest request) {
        orderRateLimiter.acquirePermission();
        return executeWithRetry("placeOrder", () -> {
            logger.info("Placing order for client {}: {}", clientId, request);
            ResponseEntity<OrderResponse> response = restTemplate.postForEntity(
                apiBaseUrl + "/orders", request, OrderResponse.class);
            logger.info("Order placed successfully: {}", response.getBody());
            return response.getBody();
        }, () -> {
            OrderResponse fallback = new OrderResponse();
            fallback.setOrderStatus("FAILED");
            fallback.setMessage("Order placement failed after retries");
            return fallback;
        });
    }
    
    @Override
    public OrderResponse modifyOrder(String clientId, String orderId, ModifyOrderRequest request) {
        orderRateLimiter.acquirePermission();
        return executeWithRetry("modifyOrder", () -> {
            logger.info("Modifying order {} for client {}: {}", orderId, clientId, request);
            ResponseEntity<OrderResponse> response = restTemplate.exchange(
                apiBaseUrl + "/orders/" + orderId, HttpMethod.PUT,
                new org.springframework.http.HttpEntity<>(request), OrderResponse.class);
            logger.info("Order modified successfully: {}", response.getBody());
            return response.getBody();
        }, () -> {
            OrderResponse fallback = new OrderResponse();
            fallback.setOrderStatus("FAILED");
            fallback.setMessage("Order modification failed after retries");
            return fallback;
        });
    }
    
    @Override
    public OrderResponse cancelOrder(String clientId, String orderId) {
        orderRateLimiter.acquirePermission();
        return executeWithRetry("cancelOrder", () -> {
            logger.info("Cancelling order {} for client {}", orderId, clientId);
            ResponseEntity<OrderResponse> response = restTemplate.exchange(
                apiBaseUrl + "/orders/" + orderId, HttpMethod.DELETE,
                new org.springframework.http.HttpEntity<>(null), OrderResponse.class);
            logger.info("Order cancelled successfully: {}", response.getBody());
            return response.getBody();
        }, () -> {
            OrderResponse fallback = new OrderResponse();
            fallback.setOrderStatus("FAILED");
            fallback.setMessage("Order cancellation failed after retries");
            return fallback;
        });
    }
    
    @Override
    public List<Order> getOrders(String clientId) {
        dataRateLimiter.acquirePermission();
        return executeWithRetry("getOrders", () -> {
            logger.info("Retrieving orders for client {}", clientId);
            ResponseEntity<Order[]> response = restTemplate.getForEntity(
                apiBaseUrl + "/orders", Order[].class);
            Order[] body = response.getBody();
            List<Order> orders = (body != null) ? Arrays.asList(body) : List.of();
            logger.info("Retrieved {} orders for client {}", orders.size(), clientId);
            return orders;
        }, List::of);
    }
    
    @Override
    public Order getOrderById(String clientId, String orderId) {
        dataRateLimiter.acquirePermission();
        return executeWithRetry("getOrderById", () -> {
            logger.info("Retrieving order {} for client {}", orderId, clientId);
            ResponseEntity<Order[]> response = restTemplate.getForEntity(
                apiBaseUrl + "/orders/" + orderId, Order[].class);
            Order[] orders = response.getBody();
            return (orders != null && orders.length > 0) ? orders[0] : null;
        }, () -> null);
    }
    
    @Override
    public Order getOrderByCorrelationId(String clientId, String correlationId) {
        dataRateLimiter.acquirePermission();
        return executeWithRetry("getOrderByCorrelationId", () -> {
            logger.info("Retrieving order by correlation ID {} for client {}", correlationId, clientId);
            ResponseEntity<Order> response = restTemplate.getForEntity(
                apiBaseUrl + "/orders/external/" + correlationId, Order.class);
            return response.getBody();
        }, () -> null);
    }


    // ========== Position Operations ==========
    
    @Override
    public List<Position> getPositions(String clientId) {
        dataRateLimiter.acquirePermission();
        return executeWithRetry("getPositions", () -> {
            logger.info("Retrieving positions for client {}", clientId);
            ResponseEntity<Position[]> response = restTemplate.getForEntity(
                apiBaseUrl + "/positions", Position[].class);
            Position[] body = response.getBody();
            List<Position> positions = (body != null) ? Arrays.asList(body) : List.of();
            logger.info("Retrieved {} positions for client {}", positions.size(), clientId);
            return positions;
        }, List::of);
    }
    
    // ========== Holdings Operations ==========
    
    @Override
    public List<Holding> getHoldings(String clientId) {
        dataRateLimiter.acquirePermission();
        return executeWithRetry("getHoldings", () -> {
            logger.info("Retrieving holdings for client {}", clientId);
            ResponseEntity<Holding[]> response = restTemplate.getForEntity(
                apiBaseUrl + "/holdings", Holding[].class);
            Holding[] body = response.getBody();
            List<Holding> holdings = (body != null) ? Arrays.asList(body) : List.of();
            logger.info("Retrieved {} holdings for client {}", holdings.size(), clientId);
            return holdings;
        }, List::of);
    }
    
    // ========== Fund Operations ==========
    
    @Override
    public FundLimit getFundLimits(String clientId) {
        dataRateLimiter.acquirePermission();
        return executeWithRetry("getFundLimits", () -> {
            logger.info("Retrieving fund limits for client {}", clientId);
            ResponseEntity<FundLimit> response = restTemplate.getForEntity(
                apiBaseUrl + "/fundlimit", FundLimit.class);
            logger.info("Retrieved fund limits: {}", response.getBody());
            return response.getBody();
        }, FundLimit::new);
    }
    
    // ========== Trade Operations ==========
    
    @Override
    public List<Trade> getTrades(String clientId) {
        dataRateLimiter.acquirePermission();
        return executeWithRetry("getTrades", () -> {
            logger.info("Retrieving trades for client {}", clientId);
            ResponseEntity<Trade[]> response = restTemplate.getForEntity(
                apiBaseUrl + "/trades", Trade[].class);
            Trade[] body = response.getBody();
            List<Trade> trades = (body != null) ? Arrays.asList(body) : List.of();
            logger.info("Retrieved {} trades for client {}", trades.size(), clientId);
            return trades;
        }, List::of);
    }
    
    @Override
    public List<Trade> getTradesByOrderId(String clientId, String orderId) {
        dataRateLimiter.acquirePermission();
        return executeWithRetry("getTradesByOrderId", () -> {
            logger.info("Retrieving trades for order {} for client {}", orderId, clientId);
            ResponseEntity<Trade[]> response = restTemplate.getForEntity(
                apiBaseUrl + "/orders/" + orderId + "/trades", Trade[].class);
            Trade[] body = response.getBody();
            List<Trade> trades = (body != null) ? Arrays.asList(body) : List.of();
            logger.info("Retrieved {} trades for order {}", trades.size(), orderId);
            return trades;
        }, List::of);
    }

    // ========== Profile Operations ==========
    
    @Override
    public UserProfile getUserProfile(String clientId) {
        dataRateLimiter.acquirePermission();
        return executeWithRetry("getUserProfile", () -> {
            logger.info("Retrieving user profile for client {}", clientId);
            ResponseEntity<UserProfile> response = restTemplate.getForEntity(
                apiBaseUrl + "/profile", UserProfile.class);
            logger.info("Retrieved user profile: {}", response.getBody());
            return response.getBody();
        }, UserProfile::new);
    }
    
    // ========== Static IP Management ==========
    
    @Override
    public IpRegistrationResponse setStaticIp(String clientId, String ip, IpFlag ipFlag) {
        dataRateLimiter.acquirePermission();
        return executeWithRetry("setStaticIp", () -> {
            logger.info("Setting static IP {} for client {} (flag: {})", ip, clientId, ipFlag);
            var requestBody = new java.util.HashMap<String, Object>();
            requestBody.put("dhanClientId", clientId);
            requestBody.put("ip", ip);
            requestBody.put("ipFlag", ipFlag.name());
            ResponseEntity<IpRegistrationResponse> response = restTemplate.postForEntity(
                apiBaseUrl + "/ip/setIP", requestBody, IpRegistrationResponse.class);
            logger.info("Static IP set successfully: {}", response.getBody());
            return response.getBody();
        }, IpRegistrationResponse::new);
    }
    
    @Override
    public IpRegistrationResponse modifyStaticIp(String clientId, String ip, IpFlag ipFlag) {
        dataRateLimiter.acquirePermission();
        return executeWithRetry("modifyStaticIp", () -> {
            logger.info("Modifying static IP {} for client {} (flag: {})", ip, clientId, ipFlag);
            var requestBody = new java.util.HashMap<String, Object>();
            requestBody.put("dhanClientId", clientId);
            requestBody.put("ip", ip);
            requestBody.put("ipFlag", ipFlag.name());
            restTemplate.put(apiBaseUrl + "/ip/modifyIP", requestBody);
            logger.info("Static IP modified successfully");
            return new IpRegistrationResponse();
        }, IpRegistrationResponse::new);
    }
    
    @Override
    public RegisteredIpInfo getRegisteredIps(String clientId) {
        dataRateLimiter.acquirePermission();
        return executeWithRetry("getRegisteredIps", () -> {
            logger.info("Retrieving registered IPs for client {}", clientId);
            ResponseEntity<RegisteredIpInfo> response = restTemplate.getForEntity(
                apiBaseUrl + "/ip/getIP", RegisteredIpInfo.class);
            logger.info("Retrieved registered IPs: {}", response.getBody());
            return response.getBody();
        }, RegisteredIpInfo::new);
    }
    
    // ========== Token Management ==========
    
    @Override
    public TokenRenewalResponse renewToken(String clientId, String currentToken) {
        dataRateLimiter.acquirePermission();
        return executeWithRetry("renewToken", () -> {
            logger.info("Renewing token for client {}", clientId);
            var requestBody = new java.util.HashMap<String, String>();
            requestBody.put("token", currentToken);
            ResponseEntity<TokenRenewalResponse> response = restTemplate.postForEntity(
                apiBaseUrl + "/RenewToken", requestBody, TokenRenewalResponse.class);
            logger.info("Token renewed successfully: {}", response.getBody());
            return response.getBody();
        }, TokenRenewalResponse::new);
    }

    // ========== Historical Data Operations ==========

    @Override
    public HistoricalCandleResponse getHistoricalDaily(String clientId, String securityId,
            String exchangeSegment, String instrument, int expiryCode,
            String fromDate, String toDate) {
        dataRateLimiter.acquirePermission();
        return executeWithRetry("getHistoricalDaily", () -> {
            logger.info("Fetching daily historical data for security {} ({}) from {} to {}", 
                securityId, exchangeSegment, fromDate, toDate);
            var requestBody = new java.util.HashMap<String, Object>();
            requestBody.put("securityId", securityId);
            requestBody.put("exchangeSegment", exchangeSegment);
            requestBody.put("instrument", instrument);
            requestBody.put("expiryCode", expiryCode);
            requestBody.put("fromDate", fromDate);
            requestBody.put("toDate", toDate);
            ResponseEntity<HistoricalCandleResponse> response = restTemplate.postForEntity(
                apiBaseUrl + "/charts/historical", requestBody, HistoricalCandleResponse.class);
            HistoricalCandleResponse body = response.getBody();
            logger.info("Retrieved {} daily candles for security {}", 
                body != null ? body.size() : 0, securityId);
            return body;
        }, HistoricalCandleResponse::new);
    }

    @Override
    public HistoricalCandleResponse getHistoricalIntraday(String clientId, String securityId,
            String exchangeSegment, String instrument, String interval,
            String fromDate, String toDate) {
        dataRateLimiter.acquirePermission();
        return executeWithRetry("getHistoricalIntraday", () -> {
            logger.info("Fetching {}m intraday data for security {} ({}) from {} to {}", 
                interval, securityId, exchangeSegment, fromDate, toDate);
            var requestBody = new java.util.HashMap<String, Object>();
            requestBody.put("securityId", securityId);
            requestBody.put("exchangeSegment", exchangeSegment);
            requestBody.put("instrument", instrument);
            requestBody.put("interval", interval);
            requestBody.put("fromDate", fromDate);
            requestBody.put("toDate", toDate);
            ResponseEntity<HistoricalCandleResponse> response = restTemplate.postForEntity(
                apiBaseUrl + "/charts/intraday", requestBody, HistoricalCandleResponse.class);
            HistoricalCandleResponse body = response.getBody();
            logger.info("Retrieved {} intraday candles for security {}", 
                body != null ? body.size() : 0, securityId);
            return body;
        }, HistoricalCandleResponse::new);
    }
}
