package vpg.cloudtrading.dhan.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import vpg.cloudtrading.dhan.model.DepthData;
import vpg.cloudtrading.dhan.model.QuoteData;
import vpg.cloudtrading.dhan.model.TickerData;

/**
 * Implementation of MarketDataService using Caffeine cache for market data storage.
 * <p>
 * Stores market data per client ID and instrument token with TTL-based expiration.
 */
@Service
public class MarketDataServiceImpl implements MarketDataService {

    private static final Logger logger = LoggerFactory.getLogger(MarketDataServiceImpl.class);

    private final Map<String, List<MarketDataListener>> listenersByClient = new ConcurrentHashMap<>();
    private final Cache<String, TickerData> tickerCache;
    private final Cache<String, QuoteData> quoteCache;
    private final Cache<String, DepthData> depthCache;

    public MarketDataServiceImpl(
            @Value("${market-data.cache.ttl-seconds:300}") long cacheTtlSeconds) {
        Duration ttl = Duration.ofSeconds(cacheTtlSeconds);
        this.tickerCache = Caffeine.newBuilder()
                .expireAfterWrite(ttl)
                .maximumSize(10000)
                .build();
        this.quoteCache = Caffeine.newBuilder()
                .expireAfterWrite(ttl)
                .maximumSize(10000)
                .build();
        this.depthCache = Caffeine.newBuilder()
                .expireAfterWrite(ttl)
                .maximumSize(10000)
                .build();
    }

    @Override
    public void processTickerData(String clientId, TickerData tickerData) {
        validateInput(clientId, tickerData);

        String cacheKey = buildCacheKey(clientId, tickerData.instrumentToken());
        tickerCache.put(cacheKey, tickerData);

        logger.debug("Processed ticker data for client {} instrument {}", clientId, tickerData.instrumentToken());

        publishEvent(clientId, tickerData.instrumentToken(), "ticker", tickerData);
    }

    @Override
    public void processQuoteData(String clientId, QuoteData quoteData) {
        validateInput(clientId, quoteData);

        String cacheKey = buildCacheKey(clientId, quoteData.instrumentToken());
        quoteCache.put(cacheKey, quoteData);

        logger.debug("Processed quote data for client {} instrument {}", clientId, quoteData.instrumentToken());

        publishEvent(clientId, quoteData.instrumentToken(), "quote", quoteData);
    }

    @Override
    public void processDepthData(String clientId, DepthData depthData) {
        validateInput(clientId, depthData);

        String cacheKey = buildCacheKey(clientId, depthData.instrumentToken());
        depthCache.put(cacheKey, depthData);

        logger.debug("Processed depth data for client {} instrument {}", clientId, depthData.instrumentToken());

        publishEvent(clientId, depthData.instrumentToken(), "depth", depthData);
    }

    @Override
    public TickerData getLatestTicker(String clientId, String instrumentToken) {
        validateInput(clientId, instrumentToken);

        String cacheKey = buildCacheKey(clientId, instrumentToken);
        return tickerCache.getIfPresent(cacheKey);
    }

    @Override
    public QuoteData getLatestQuote(String clientId, String instrumentToken) {
        validateInput(clientId, instrumentToken);

        String cacheKey = buildCacheKey(clientId, instrumentToken);
        return quoteCache.getIfPresent(cacheKey);
    }

    @Override
    public DepthData getLatestDepth(String clientId, String instrumentToken) {
        validateInput(clientId, instrumentToken);

        String cacheKey = buildCacheKey(clientId, instrumentToken);
        return depthCache.getIfPresent(cacheKey);
    }

    @Override
    public void subscribeToMarketData(String clientId, MarketDataListener listener) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("clientId cannot be null or empty");
        }
        if (listener == null) {
            throw new IllegalArgumentException("listener cannot be null");
        }

        listenersByClient.computeIfAbsent(clientId, k -> new ArrayList<>()).add(listener);

        logger.debug("Subscribed listener to market data events for client {}", clientId);
    }

    @Override
    public void unsubscribeFromMarketData(String clientId, MarketDataListener listener) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("clientId cannot be null or empty");
        }
        if (listener == null) {
            throw new IllegalArgumentException("listener cannot be null");
        }

        List<MarketDataListener> clientListeners = listenersByClient.get(clientId);
        if (clientListeners != null) {
            clientListeners.remove(listener);
            if (clientListeners.isEmpty()) {
                listenersByClient.remove(clientId);
            }
            logger.debug("Unsubscribed listener from market data events for client {}", clientId);
        }
    }

    /**
     * Validates input parameters.
     */
    private void validateInput(String clientId, Object data) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("clientId cannot be null or empty");
        }
        if (data == null) {
            throw new IllegalArgumentException("data cannot be null");
        }
    }

    /**
     * Validates input parameters for get methods.
     */
    private void validateInput(String clientId, String instrumentToken) {
        if (clientId == null || clientId.trim().isEmpty()) {
            throw new IllegalArgumentException("clientId cannot be null or empty");
        }
        if (instrumentToken == null || instrumentToken.trim().isEmpty()) {
            throw new IllegalArgumentException("instrumentToken cannot be null or empty");
        }
    }

    /**
     * Builds a cache key from client ID and instrument token.
     */
    private String buildCacheKey(String clientId, String instrumentToken) {
        return clientId + ":" + instrumentToken;
    }

    /**
     * Publishes market data event to subscribed listeners.
     */
    private void publishEvent(String clientId, String instrumentToken, String eventType, Object data) {
        List<MarketDataListener> clientListeners = listenersByClient.get(clientId);
        if (clientListeners != null) {
            for (MarketDataListener listener : new ArrayList<>(clientListeners)) {
                try {
                    switch (eventType) {
                        case "ticker" -> listener.onTickerData(clientId, (TickerData) data);
                        case "quote" -> listener.onQuoteData(clientId, (QuoteData) data);
                        case "depth" -> listener.onDepthData(clientId, (DepthData) data);
                    }
                } catch (Exception e) {
                    logger.error("Error notifying listener for client {} instrument {}", clientId, instrumentToken, e);
                }
            }
        }
    }
}
