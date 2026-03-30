package vpg.cloudtrading.dhan.strategy.ta4j;

import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.AbstractIndicator;
import org.ta4j.core.num.Num;

import vpg.cloudtrading.dhan.model.DepthData;
import vpg.cloudtrading.dhan.model.DepthLevel;

/**
 * Custom indicator that computes the ratio of total bid volume to total ask
 * volume from the latest order book depth data.
 *
 * <p>A value &gt; 1 indicates more buying pressure; &lt; 1 indicates more
 * selling pressure.</p>
 */
public class OrderBookImbalanceIndicator extends AbstractIndicator<Num> {

    private final MarketDataBridge bridge;
    private final String instrumentToken;

    public OrderBookImbalanceIndicator(BarSeries series, MarketDataBridge bridge, String instrumentToken) {
        super(series);
        this.bridge = bridge;
        this.instrumentToken = instrumentToken;
    }

    @Override
    public Num getValue(int index) {
        DepthData depth = bridge.getLatestDepth(instrumentToken);
        if (depth == null || depth.bids() == null || depth.asks() == null
                || depth.bids().isEmpty() || depth.asks().isEmpty()) {
            return getBarSeries().numFactory().numOf(1); // neutral ratio when no depth data
        }

        long totalBidVolume = depth.bids().stream().mapToLong(DepthLevel::quantity).sum();
        long totalAskVolume = depth.asks().stream().mapToLong(DepthLevel::quantity).sum();

        if (totalAskVolume == 0) {
            return getBarSeries().numFactory().numOf(0);
        }

        return getBarSeries().numFactory().numOf((double) totalBidVolume / totalAskVolume);
    }

    @Override
    public int getCountOfUnstableBars() {
        return 0;
    }
}
