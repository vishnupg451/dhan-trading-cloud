package vpg.cloudtrading.dhan.strategy.ta4j;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.ta4j.core.Bar;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;

import vpg.cloudtrading.dhan.model.DepthData;
import vpg.cloudtrading.dhan.model.DepthLevel;

/**
 * Unit tests for custom indicator edge cases and BarAggregator edge cases
 * not already covered by existing tests.
 *
 * Requirements: 7.1, 7.2
 */
class CustomIndicatorEdgeCaseTest {

    private static final String INSTRUMENT = "INST_TEST";
    private static final String CLIENT_ID = "testClient";

    private MarketDataBridge bridge;
    private BarSeries series;

    @BeforeEach
    void setUp() {
        bridge = new MarketDataBridge();
        series = new BaseBarSeriesBuilder().withName("test-series").build();
        series.barBuilder()
                .timePeriod(Duration.ofMinutes(1))
                .endTime(Instant.now())
                .openPrice(100.0)
                .highPrice(105.0)
                .lowPrice(95.0)
                .closePrice(102.0)
                .volume(1000.0)
                .add();
    }

    // ----------------------------------------------------------------
    // OrderBookImbalanceIndicator edge cases
    // ----------------------------------------------------------------

    @Nested
    @DisplayName("OrderBookImbalanceIndicator edge cases")
    class ObiEdgeCases {

        @Test
        void obiReturnsNeutralWhenNoDepthData() {
            OrderBookImbalanceIndicator obi = new OrderBookImbalanceIndicator(series, bridge, INSTRUMENT);
            // No depth data stored — should return 1 (neutral)
            assertThat(obi.getValue(0).doubleValue())
                    .isCloseTo(1.0, within(0.0001));
        }

        @Test
        void obiReturnsNeutralWhenBidsEmpty() {
            DepthData depth = new DepthData(INSTRUMENT, "NSE_EQ", "2025-01-15T10:00:00", 100.0,
                    Collections.emptyList(),
                    List.of(new DepthLevel(BigDecimal.valueOf(101.0), 200, 5)));
            bridge.onDepthData(CLIENT_ID, depth);

            OrderBookImbalanceIndicator obi = new OrderBookImbalanceIndicator(series, bridge, INSTRUMENT);
            assertThat(obi.getValue(0).doubleValue())
                    .isCloseTo(1.0, within(0.0001));
        }

        @Test
        void obiReturnsNeutralWhenAsksEmpty() {
            DepthData depth = new DepthData(INSTRUMENT, "NSE_EQ", "2025-01-15T10:00:00", 100.0,
                    List.of(new DepthLevel(BigDecimal.valueOf(99.0), 100, 3)),
                    Collections.emptyList());
            bridge.onDepthData(CLIENT_ID, depth);

            OrderBookImbalanceIndicator obi = new OrderBookImbalanceIndicator(series, bridge, INSTRUMENT);
            assertThat(obi.getValue(0).doubleValue())
                    .isCloseTo(1.0, within(0.0001));
        }

        @Test
        void obiReturnsZeroWhenTotalAskVolumeIsZero() {
            DepthData depth = new DepthData(INSTRUMENT, "NSE_EQ", "2025-01-15T10:00:00", 100.0,
                    List.of(new DepthLevel(BigDecimal.valueOf(99.0), 100, 3)),
                    List.of(new DepthLevel(BigDecimal.valueOf(101.0), 0, 1)));
            bridge.onDepthData(CLIENT_ID, depth);

            OrderBookImbalanceIndicator obi = new OrderBookImbalanceIndicator(series, bridge, INSTRUMENT);
            assertThat(obi.getValue(0).doubleValue())
                    .isCloseTo(0.0, within(0.0001));
        }

        @Test
        void obiWithSingleLevelDepth() {
            DepthData depth = new DepthData(INSTRUMENT, "NSE_EQ", "2025-01-15T10:00:00", 100.0,
                    List.of(new DepthLevel(BigDecimal.valueOf(99.0), 100, 3)),
                    List.of(new DepthLevel(BigDecimal.valueOf(101.0), 200, 5)));
            bridge.onDepthData(CLIENT_ID, depth);

            OrderBookImbalanceIndicator obi = new OrderBookImbalanceIndicator(series, bridge, INSTRUMENT);
            // 100 / 200 = 0.5
            assertThat(obi.getValue(0).doubleValue())
                    .isCloseTo(0.5, within(0.0001));
        }

        @Test
        void obiWithMultipleLevels() {
            DepthData depth = new DepthData(INSTRUMENT, "NSE_EQ", "2025-01-15T10:00:00", 100.0,
                    List.of(
                            new DepthLevel(BigDecimal.valueOf(99.0), 100, 3),
                            new DepthLevel(BigDecimal.valueOf(98.5), 150, 4),
                            new DepthLevel(BigDecimal.valueOf(98.0), 50, 2)),
                    List.of(
                            new DepthLevel(BigDecimal.valueOf(101.0), 200, 5),
                            new DepthLevel(BigDecimal.valueOf(101.5), 100, 3)));
            bridge.onDepthData(CLIENT_ID, depth);

            OrderBookImbalanceIndicator obi = new OrderBookImbalanceIndicator(series, bridge, INSTRUMENT);
            // totalBid = 100+150+50 = 300, totalAsk = 200+100 = 300 → ratio = 1.0
            assertThat(obi.getValue(0).doubleValue())
                    .isCloseTo(1.0, within(0.0001));
        }
    }

    // ----------------------------------------------------------------
    // BidAskSpreadIndicator edge cases
    // ----------------------------------------------------------------

    @Nested
    @DisplayName("BidAskSpreadIndicator edge cases")
    class SpreadEdgeCases {

        @Test
        void spreadReturnsZeroWhenNoDepthData() {
            BidAskSpreadIndicator spread = new BidAskSpreadIndicator(series, bridge, INSTRUMENT);
            assertThat(spread.getValue(0).doubleValue())
                    .isCloseTo(0.0, within(0.0001));
        }

        @Test
        void spreadReturnsZeroWhenBidsEmpty() {
            DepthData depth = new DepthData(INSTRUMENT, "NSE_EQ", "2025-01-15T10:00:00", 100.0,
                    Collections.emptyList(),
                    List.of(new DepthLevel(BigDecimal.valueOf(101.0), 200, 5)));
            bridge.onDepthData(CLIENT_ID, depth);

            BidAskSpreadIndicator spread = new BidAskSpreadIndicator(series, bridge, INSTRUMENT);
            assertThat(spread.getValue(0).doubleValue())
                    .isCloseTo(0.0, within(0.0001));
        }

        @Test
        void spreadReturnsZeroWhenAsksEmpty() {
            DepthData depth = new DepthData(INSTRUMENT, "NSE_EQ", "2025-01-15T10:00:00", 100.0,
                    List.of(new DepthLevel(BigDecimal.valueOf(99.0), 100, 3)),
                    Collections.emptyList());
            bridge.onDepthData(CLIENT_ID, depth);

            BidAskSpreadIndicator spread = new BidAskSpreadIndicator(series, bridge, INSTRUMENT);
            assertThat(spread.getValue(0).doubleValue())
                    .isCloseTo(0.0, within(0.0001));
        }

        @Test
        void spreadWithSingleLevelDepth() {
            DepthData depth = new DepthData(INSTRUMENT, "NSE_EQ", "2025-01-15T10:00:00", 100.0,
                    List.of(new DepthLevel(BigDecimal.valueOf(100.00), 100, 3)),
                    List.of(new DepthLevel(BigDecimal.valueOf(101.50), 200, 5)));
            bridge.onDepthData(CLIENT_ID, depth);

            BidAskSpreadIndicator spread = new BidAskSpreadIndicator(series, bridge, INSTRUMENT);
            // 101.50 - 100.00 = 1.50
            assertThat(spread.getValue(0).doubleValue())
                    .isCloseTo(1.50, within(0.0001));
        }

        @Test
        void spreadWithNarrowSpread() {
            DepthData depth = new DepthData(INSTRUMENT, "NSE_EQ", "2025-01-15T10:00:00", 100.0,
                    List.of(new DepthLevel(BigDecimal.valueOf(100.00), 100, 3)),
                    List.of(new DepthLevel(BigDecimal.valueOf(100.01), 200, 5)));
            bridge.onDepthData(CLIENT_ID, depth);

            BidAskSpreadIndicator spread = new BidAskSpreadIndicator(series, bridge, INSTRUMENT);
            // 100.01 - 100.00 = 0.01
            assertThat(spread.getValue(0).doubleValue())
                    .isCloseTo(0.01, within(0.0001));
        }
    }

    // ----------------------------------------------------------------
    // BarAggregator edge cases (not already in BarAggregatorTest)
    // ----------------------------------------------------------------

    @Nested
    @DisplayName("BarAggregator additional edge cases")
    class BarAggregatorEdgeCases {

        private static final ZonedDateTime BASE_TIME =
                ZonedDateTime.of(2025, 1, 15, 9, 30, 0, 0, ZoneId.of("Asia/Kolkata"));

        @Test
        void tickExactlyOnPeriodBoundary() {
            BarAggregator agg = new BarAggregator(Duration.ofMinutes(1));
            agg.addTick(100.0, 500, BASE_TIME);
            agg.addTick(105.0, 300, BASE_TIME.plusSeconds(30));

            // Tick at exactly periodStart + barPeriod (60s) — should close the bar
            Optional<Bar> result = agg.addTick(110.0, 200, BASE_TIME.plusSeconds(60));

            assertThat(result).isPresent();
            Bar bar = result.get();
            assertThat(bar.getOpenPrice().doubleValue()).isCloseTo(100.0, within(0.001));
            assertThat(bar.getHighPrice().doubleValue()).isCloseTo(105.0, within(0.001));
            assertThat(bar.getLowPrice().doubleValue()).isCloseTo(100.0, within(0.001));
            assertThat(bar.getClosePrice().doubleValue()).isCloseTo(105.0, within(0.001));
            assertThat(bar.getVolume().doubleValue()).isCloseTo(800.0, within(0.001));
        }

        @Test
        void multipleTicksAtSameTimestamp() {
            BarAggregator agg = new BarAggregator(Duration.ofMinutes(1));
            agg.addTick(100.0, 100, BASE_TIME);
            agg.addTick(102.0, 200, BASE_TIME);
            agg.addTick(98.0, 150, BASE_TIME);
            agg.addTick(101.0, 50, BASE_TIME);

            // Close the bar
            Optional<Bar> result = agg.addTick(110.0, 10, BASE_TIME.plusMinutes(2));

            assertThat(result).isPresent();
            Bar bar = result.get();
            assertThat(bar.getOpenPrice().doubleValue()).isCloseTo(100.0, within(0.001));
            assertThat(bar.getHighPrice().doubleValue()).isCloseTo(102.0, within(0.001));
            assertThat(bar.getLowPrice().doubleValue()).isCloseTo(98.0, within(0.001));
            assertThat(bar.getClosePrice().doubleValue()).isCloseTo(101.0, within(0.001));
            assertThat(bar.getVolume().doubleValue()).isCloseTo(500.0, within(0.001));
        }

        @Test
        void negativePriceStillWorks() {
            BarAggregator agg = new BarAggregator(Duration.ofMinutes(1));
            agg.addTick(-5.0, 100, BASE_TIME);
            agg.addTick(-3.0, 200, BASE_TIME.plusSeconds(20));
            agg.addTick(-8.0, 50, BASE_TIME.plusSeconds(40));

            Optional<Bar> result = agg.addTick(1.0, 10, BASE_TIME.plusMinutes(2));

            assertThat(result).isPresent();
            Bar bar = result.get();
            assertThat(bar.getOpenPrice().doubleValue()).isCloseTo(-5.0, within(0.001));
            assertThat(bar.getHighPrice().doubleValue()).isCloseTo(-3.0, within(0.001));
            assertThat(bar.getLowPrice().doubleValue()).isCloseTo(-8.0, within(0.001));
            assertThat(bar.getClosePrice().doubleValue()).isCloseTo(-8.0, within(0.001));
            assertThat(bar.getVolume().doubleValue()).isCloseTo(350.0, within(0.001));
        }
    }
}
