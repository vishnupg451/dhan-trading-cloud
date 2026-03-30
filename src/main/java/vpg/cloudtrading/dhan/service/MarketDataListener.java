package vpg.cloudtrading.dhan.service;

import vpg.cloudtrading.dhan.model.DepthData;
import vpg.cloudtrading.dhan.model.QuoteData;
import vpg.cloudtrading.dhan.model.TickerData;

/**
 * Listener interface for receiving market data events.
 * <p>
 * Implementations of this interface will be notified when new market data
 * is processed by the MarketDataService.
 */
public interface MarketDataListener {

    /**
     * Called when new ticker data is received.
     *
     * @param clientId the Dhan client ID
     * @param tickerData the ticker data that was processed
     */
    void onTickerData(String clientId, TickerData tickerData);

    /**
     * Called when new quote data is received.
     *
     * @param clientId the Dhan client ID
     * @param quoteData the quote data that was processed
     */
    void onQuoteData(String clientId, QuoteData quoteData);

    /**
     * Called when new depth data is received.
     *
     * @param clientId the Dhan client ID
     * @param depthData the depth data that was processed
     */
    void onDepthData(String clientId, DepthData depthData);
}
