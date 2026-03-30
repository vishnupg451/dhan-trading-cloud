package vpg.cloudtrading.dhan.strategy.ta4j;

import java.math.BigDecimal;

import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.AbstractIndicator;
import org.ta4j.core.num.Num;

import vpg.cloudtrading.dhan.model.DepthData;

/**
 * Custom indicator that computes the spread between the best ask price and
 * the best bid price from the latest order book depth data.
 *
 * <p>A tighter spread generally indicates higher liquidity.</p>
 */
public class BidAskSpreadIndicator extends AbstractIndicator<Num> {

    private final MarketDataBridge bridge;
    private final String instrumentToken;

    public BidAskSpreadIndicator(BarSeries series, MarketDataBridge bridge, String instrumentToken) {
        super(series);
        this.bridge = bridge;
        this.instrumentToken = instrumentToken;
    }

    @Override
    public Num getValue(int index) {
        DepthData depth = bridge.getLatestDepth(instrumentToken);
        if (depth == null || depth.bids() == null || depth.asks() == null
                || depth.bids().isEmpty() || depth.asks().isEmpty()) {
            return getBarSeries().numFactory().numOf(0);
        }

        BigDecimal bestAsk = depth.asks().get(0).price();
        BigDecimal bestBid = depth.bids().get(0).price();

        return getBarSeries().numFactory().numOf(bestAsk.subtract(bestBid));
    }

    @Override
    public int getCountOfUnstableBars() {
        return 0;
    }
}
