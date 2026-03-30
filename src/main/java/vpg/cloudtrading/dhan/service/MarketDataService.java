package vpg.cloudtrading.dhan.service;

import vpg.cloudtrading.dhan.model.DepthData;
import vpg.cloudtrading.dhan.model.QuoteData;
import vpg.cloudtrading.dhan.model.TickerData;

/**
 * Interface for processing and distributing market data to consumers.
 * <p>
 * This service is responsible for:
 * <ul>
 *   <li>Parsing WebSocket messages based on subscription mode</li>
 *   <li>Handling different depth levels (5 depth, 20 depth)</li>
 *   <li>Caching latest market data per instrument</li>
 *   <li>Publishing market data events to internal event bus</li>
 *   <li>Validating data integrity</li>
 * </ul>
 */
public interface MarketDataService {

    /**
     * Processes ticker data from WebSocket message.
     * <p>
     * Ticker data contains the latest traded price (LTP), volume, and OHLC data.
     *
     * @param clientId the Dhan client ID
     * @param tickerData the ticker data to process
     * @throws IllegalArgumentException if clientId is null or empty, or tickerData is null
     */
    void processTickerData(String clientId, TickerData tickerData);

    /**
     * Processes quote data from WebSocket message.
     * <p>
     * Quote data contains bid/ask prices and quantities at multiple levels.
     *
     * @param clientId the Dhan client ID
     * @param quoteData the quote data to process
     * @throws IllegalArgumentException if clientId is null or empty, or quoteData is null
     */
    void processQuoteData(String clientId, QuoteData quoteData);

    /**
     * Processes depth data from WebSocket message.
     * <p>
     * Depth data contains bid/ask prices and quantities at multiple levels (5 or 20 levels).
     *
     * @param clientId the Dhan client ID
     * @param depthData the depth data to process
     * @throws IllegalArgumentException if clientId is null or empty, or depthData is null
     */
    void processDepthData(String clientId, DepthData depthData);

    /**
     * Gets the latest ticker data for a specific instrument.
     *
     * @param clientId the Dhan client ID
     * @param instrumentToken the instrument token
     * @return the latest TickerData, or null if not found
     * @throws IllegalArgumentException if clientId or instrumentToken is null or empty
     */
    TickerData getLatestTicker(String clientId, String instrumentToken);

    /**
     * Gets the latest quote data for a specific instrument.
     *
     * @param clientId the Dhan client ID
     * @param instrumentToken the instrument token
     * @return the latest QuoteData, or null if not found
     * @throws IllegalArgumentException if clientId or instrumentToken is null or empty
     */
    QuoteData getLatestQuote(String clientId, String instrumentToken);

    /**
     * Gets the latest depth data for a specific instrument.
     *
     * @param clientId the Dhan client ID
     * @param instrumentToken the instrument token
     * @return the latest DepthData, or null if not found
     * @throws IllegalArgumentException if clientId or instrumentToken is null or empty
     */
    DepthData getLatestDepth(String clientId, String instrumentToken);

    /**
     * Subscribes a listener to market data events for a client.
     * <p>
     * The listener will be notified whenever new market data is processed for any
     * instrument belonging to the specified client.
     *
     * @param clientId the Dhan client ID
     * @param listener the market data listener to subscribe
     * @throws IllegalArgumentException if clientId is null or empty, or listener is null
     */
    void subscribeToMarketData(String clientId, MarketDataListener listener);

    /**
     * Unsubscribes a listener from market data events.
     *
     * @param clientId the Dhan client ID
     * @param listener the market data listener to unsubscribe
     * @throws IllegalArgumentException if clientId is null or empty, or listener is null
     */
    void unsubscribeFromMarketData(String clientId, MarketDataListener listener);
}
