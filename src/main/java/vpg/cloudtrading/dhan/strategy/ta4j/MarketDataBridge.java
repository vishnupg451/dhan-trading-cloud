package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.ta4j.core.Bar;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;

import vpg.cloudtrading.dhan.model.DepthData;
import vpg.cloudtrading.dhan.model.QuoteData;
import vpg.cloudtrading.dhan.model.TickerData;
import vpg.cloudtrading.dhan.service.MarketDataListener;

/**
 * Bridges incoming WebSocket market data into ta4j bar series.
 *
 * <p>Converts {@link TickerData} ticks into time-period bars via per-instrument
 * {@link BarAggregator}s, appends completed bars to per-instrument
 * {@link BarSeries}, and fans out notifications to all subscribed
 * {@link BarListener} instances.</p>
 *
 * <p>Also stores the latest {@link DepthData} per instrument for use by
 * custom indicators (e.g. OrderBookImbalanceIndicator).</p>
 */
@Component
public class MarketDataBridge implements MarketDataListener {

    private static final Logger log = LoggerFactory.getLogger(MarketDataBridge.class);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final int DEFAULT_MAX_BAR_COUNT = 500;

    /** instrument → list of subscribed listeners */
    private final Map<String, List<BarListener>> subscribers = new ConcurrentHashMap<>();

    /** instrument → bar aggregator */
    private final Map<String, BarAggregator> aggregators = new ConcurrentHashMap<>();

    /** instrument → bar series */
    private final Map<String, BarSeries> barSeriesMap = new ConcurrentHashMap<>();

    /** instrument → latest depth data for custom indicators */
    private final Map<String, DepthData> latestDepth = new ConcurrentHashMap<>();

    // ----------------------------------------------------------------
    // Subscription management
    // ----------------------------------------------------------------

    /**
     * Subscribes a listener to bar notifications for the given instrument.
     * Creates a {@link BarAggregator} and {@link BarSeries} for the instrument
     * if they don't already exist.
     *
     * @param instrumentToken the instrument to subscribe to
     * @param listener        the listener to notify on completed bars
     * @param barPeriod       the bar aggregation period
     */
    public void subscribe(String instrumentToken, BarListener listener, Duration barPeriod) {
        if (instrumentToken == null || listener == null || barPeriod == null) {
            throw new IllegalArgumentException("instrumentToken, listener, and barPeriod must not be null");
        }

        subscribers.computeIfAbsent(instrumentToken, k -> new CopyOnWriteArrayList<>()).add(listener);

        aggregators.computeIfAbsent(instrumentToken, k -> {
            log.info("Creating BarAggregator for instrument {} with period {}", instrumentToken, barPeriod);
            return new BarAggregator(barPeriod);
        });

        barSeriesMap.computeIfAbsent(instrumentToken, k -> {
            log.info("Creating BarSeries for instrument {}", instrumentToken);
            BarSeries series = new BaseBarSeriesBuilder()
                    .withName("series-" + instrumentToken)
                    .build();
            series.setMaximumBarCount(DEFAULT_MAX_BAR_COUNT);
            return series;
        });

        log.info("Subscribed listener for instrument {}", instrumentToken);
    }

    /**
     * Unsubscribes a listener from bar notifications for the given instrument.
     * If no subscribers remain, cleans up the aggregator and series.
     *
     * @param instrumentToken the instrument to unsubscribe from
     * @param listener        the listener to remove
     */
    public void unsubscribe(String instrumentToken, BarListener listener) {
        if (instrumentToken == null || listener == null) {
            return;
        }

        List<BarListener> listeners = subscribers.get(instrumentToken);
        if (listeners != null) {
            listeners.remove(listener);
            if (listeners.isEmpty()) {
                subscribers.remove(instrumentToken);
                aggregators.remove(instrumentToken);
                barSeriesMap.remove(instrumentToken);
                log.info("No subscribers left for instrument {}; cleaned up aggregator and series", instrumentToken);
            }
        }
    }

    // ----------------------------------------------------------------
    // MarketDataListener callbacks
    // ----------------------------------------------------------------

    @Override
    public void onTickerData(String clientId, TickerData tickerData) {
        if (tickerData == null) {
            log.warn("Received null TickerData for clientId {}", clientId);
            return;
        }

        String instrumentToken = tickerData.instrumentToken();
        if (instrumentToken == null) {
            log.warn("TickerData has null instrumentToken for clientId {}", clientId);
            return;
        }

        BarAggregator aggregator = aggregators.get(instrumentToken);
        if (aggregator == null) {
            // No subscriber for this instrument — ignore
            return;
        }

        Double ltp = tickerData.ltp();
        Long volume = tickerData.volume();
        if (ltp == null || volume == null) {
            log.debug("Skipping tick with null ltp or volume for instrument {}", instrumentToken);
            return;
        }

        ZonedDateTime timestamp = resolveTimestamp(tickerData.timestamp());

        Optional<Bar> completedBar = aggregator.addTick(ltp, volume, timestamp);
        completedBar.ifPresent(bar -> {
            appendBarAndNotify(instrumentToken, bar);
        });
    }

    @Override
    public void onQuoteData(String clientId, QuoteData quoteData) {
        if (quoteData == null) {
            log.debug("Received null QuoteData for clientId {}", clientId);
            return;
        }
        log.debug("QuoteData received for instrument {} — ltp={}, volume={}",
                quoteData.instrumentToken(), quoteData.ltp(), quoteData.volume());
    }

    @Override
    public void onDepthData(String clientId, DepthData depthData) {
        if (depthData == null) {
            log.warn("Received null DepthData for clientId {}", clientId);
            return;
        }

        String instrumentToken = depthData.instrumentToken();
        if (instrumentToken == null) {
            log.warn("DepthData has null instrumentToken for clientId {}", clientId);
            return;
        }

        latestDepth.put(instrumentToken, depthData);
        log.debug("Updated latest depth for instrument {}", instrumentToken);
    }

    // ----------------------------------------------------------------
    // Accessors
    // ----------------------------------------------------------------

    /**
     * Returns the latest {@link DepthData} for the given instrument, or
     * {@code null} if no depth data has been received.
     */
    public DepthData getLatestDepth(String instrumentToken) {
        return latestDepth.get(instrumentToken);
    }

    /**
     * Returns the {@link BarSeries} for the given instrument, or {@code null}
     * if no series exists (i.e. no subscriber has been registered).
     */
    public BarSeries getBarSeries(String instrumentToken) {
        return barSeriesMap.get(instrumentToken);
    }

    // ----------------------------------------------------------------
    // Internal helpers
    // ----------------------------------------------------------------

    private void appendBarAndNotify(String instrumentToken, Bar bar) {
        BarSeries series = barSeriesMap.get(instrumentToken);
        if (series != null) {
            series.addBar(bar);
            log.debug("Appended bar to series for instrument {} — endTime={}", instrumentToken, bar.getEndTime());
        }

        List<BarListener> listeners = subscribers.get(instrumentToken);
        if (listeners != null) {
            for (BarListener listener : listeners) {
                try {
                    listener.onBarAdded(instrumentToken, bar);
                } catch (Exception e) {
                    log.error("Error notifying listener for instrument {}: {}", instrumentToken, e.getMessage(), e);
                }
            }
        }
    }

    private ZonedDateTime resolveTimestamp(String timestampStr) {
        if (timestampStr != null && !timestampStr.isBlank()) {
            try {
                LocalDateTime ldt = LocalDateTime.parse(timestampStr);
                return ldt.atZone(IST);
            } catch (Exception e) {
                log.debug("Could not parse timestamp '{}', using current time", timestampStr);
            }
        }
        return ZonedDateTime.now(IST);
    }
}
