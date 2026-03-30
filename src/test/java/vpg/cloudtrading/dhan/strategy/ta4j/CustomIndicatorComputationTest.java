package vpg.cloudtrading.dhan.strategy.ta4j;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import vpg.cloudtrading.dhan.model.DepthData;
import vpg.cloudtrading.dhan.model.DepthLevel;

/**
 * Property 10: Custom Indicator Computation from Depth Data
 *
 * For any DepthData with non-empty bids and asks lists:
 * - OrderBookImbalanceIndicator SHALL return totalBidVolume / totalAskVolume
 * - BidAskSpreadIndicator SHALL return bestAskPrice - bestBidPrice
 * Both computed from the latest depth data.
 *
 * Validates: Requirements 7.1, 7.2, 7.3
 */
// Feature: ta4j-strategy-engine, Property 10: Custom Indicator Computation from Depth Data
class CustomIndicatorComputationTest {

    /**
     * **Validates: Requirements 7.1, 7.2, 7.3**
     *
     * OrderBookImbalanceIndicator returns totalBidVolume / totalAskVolume,
     * and BidAskSpreadIndicator returns bestAskPrice - bestBidPrice.
     */
    @Property(tries = 100)
    void customIndicatorsComputeCorrectValuesFromDepthData(
            @ForAll("depthDataWithBidsAsks") DepthData depthData) {

        String instrumentToken = depthData.instrumentToken();

        // Store depth data in bridge
        MarketDataBridge bridge = new MarketDataBridge();
        bridge.onDepthData("testClient", depthData);

        // Create a minimal BarSeries with one bar
        BarSeries series = new BaseBarSeriesBuilder()
                .withName("test-series")
                .build();
        series.barBuilder()
                .timePeriod(Duration.ofMinutes(1))
                .endTime(Instant.now())
                .openPrice(100.0)
                .highPrice(105.0)
                .lowPrice(95.0)
                .closePrice(102.0)
                .volume(1000.0)
                .add();

        // Create indicators
        OrderBookImbalanceIndicator obi = new OrderBookImbalanceIndicator(series, bridge, instrumentToken);
        BidAskSpreadIndicator spread = new BidAskSpreadIndicator(series, bridge, instrumentToken);

        // Compute expected OBI
        long totalBidVolume = depthData.bids().stream().mapToLong(DepthLevel::quantity).sum();
        long totalAskVolume = depthData.asks().stream().mapToLong(DepthLevel::quantity).sum();
        double expectedOBI = (double) totalBidVolume / totalAskVolume;

        // Compute expected spread
        BigDecimal expectedSpread = depthData.asks().get(0).price()
                .subtract(depthData.bids().get(0).price());

        // Assert OBI
        assertThat(obi.getValue(0).doubleValue())
                .as("OBI should equal totalBidVolume / totalAskVolume")
                .isCloseTo(expectedOBI, within(0.0001));

        // Assert spread
        assertThat(spread.getValue(0).doubleValue())
                .as("Spread should equal bestAsk - bestBid")
                .isCloseTo(expectedSpread.doubleValue(), within(0.0001));
    }

    @Provide
    Arbitrary<DepthData> depthDataWithBidsAsks() {
        Arbitrary<String> instrumentTokens = Arbitraries.integers().between(1, 99999)
                .map(i -> "INST_" + i);
        Arbitrary<String> exchangeSegments = Arbitraries.of("NSE_EQ", "BSE_EQ", "NSE_FNO", "MCX_COMM");
        Arbitrary<String> timestamps = Arbitraries.integers().between(0, 23)
                .flatMap(h -> Arbitraries.integers().between(0, 59)
                        .map(m -> String.format("2025-01-15T%02d:%02d:00", h, m)));
        Arbitrary<Double> ltps = Arbitraries.doubles().between(0.01, 50000.0);

        Arbitrary<DepthLevel> depthLevelArb = Combinators.combine(
                Arbitraries.bigDecimals().between(BigDecimal.valueOf(0.01), BigDecimal.valueOf(50000.0)),
                Arbitraries.longs().between(1, 100_000),
                Arbitraries.integers().between(1, 500)
        ).as(DepthLevel::new);

        Arbitrary<List<DepthLevel>> bidsArb = depthLevelArb.list().ofMinSize(1).ofMaxSize(5);
        Arbitrary<List<DepthLevel>> asksArb = depthLevelArb.list().ofMinSize(1).ofMaxSize(5);

        return Combinators.combine(instrumentTokens, exchangeSegments, timestamps, ltps, bidsArb, asksArb)
                .as(DepthData::new);
    }
}
