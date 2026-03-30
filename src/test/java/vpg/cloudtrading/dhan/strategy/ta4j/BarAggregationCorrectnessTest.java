package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import org.ta4j.core.Bar;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 8: Bar Aggregation Correctness
 *
 * For any non-empty sequence of ticks (price, volume, timestamp) within a single
 * bar period, the aggregated Bar SHALL have:
 * - open equal to the first tick's price
 * - high equal to the maximum price
 * - low equal to the minimum price
 * - close equal to the last tick's price
 * - volume equal to the sum of all tick volumes
 *
 * Validates: Requirements 6.2, 6.3
 */
// Feature: ta4j-strategy-engine, Property 8: Bar Aggregation Correctness
class BarAggregationCorrectnessTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final ZonedDateTime BASE_TIME =
            ZonedDateTime.of(2025, 1, 15, 9, 30, 0, 0, IST);
    private static final Duration BAR_PERIOD = Duration.ofMinutes(1);

    /**
     * **Validates: Requirements 6.2, 6.3**
     */
    @Property(tries = 100)
    void aggregatedBarHasCorrectOHLCV(@ForAll("tickSequences") List<Tick> ticks) {
        BarAggregator aggregator = new BarAggregator(BAR_PERIOD);

        // Feed all ticks — they should all be within the 1-minute period, so addTick returns empty
        for (Tick tick : ticks) {
            Optional<Bar> result = aggregator.addTick(tick.price(), tick.volume(), tick.timestamp());
            assertThat(result).isEmpty();
        }

        // Force close to get the bar
        Optional<Bar> barOpt = aggregator.forceClose(BASE_TIME.plus(BAR_PERIOD));
        assertThat(barOpt).isPresent();

        Bar bar = barOpt.get();

        // Open = first tick's price
        double expectedOpen = ticks.get(0).price();
        assertThat(bar.getOpenPrice().doubleValue())
                .as("open should equal first tick price")
                .isCloseTo(expectedOpen, within(0.0001));

        // High = maximum price
        double expectedHigh = ticks.stream().mapToDouble(Tick::price).max().orElseThrow();
        assertThat(bar.getHighPrice().doubleValue())
                .as("high should equal max tick price")
                .isCloseTo(expectedHigh, within(0.0001));

        // Low = minimum price
        double expectedLow = ticks.stream().mapToDouble(Tick::price).min().orElseThrow();
        assertThat(bar.getLowPrice().doubleValue())
                .as("low should equal min tick price")
                .isCloseTo(expectedLow, within(0.0001));

        // Close = last tick's price
        double expectedClose = ticks.get(ticks.size() - 1).price();
        assertThat(bar.getClosePrice().doubleValue())
                .as("close should equal last tick price")
                .isCloseTo(expectedClose, within(0.0001));

        // Volume = sum of all tick volumes
        long expectedVolume = ticks.stream().mapToLong(Tick::volume).sum();
        assertThat(bar.getVolume().doubleValue())
                .as("volume should equal sum of all tick volumes")
                .isCloseTo((double) expectedVolume, within(0.0001));
    }

    @Provide
    Arbitrary<List<Tick>> tickSequences() {
        // Generate 1 to 50 ticks, all within a single 1-minute bar period
        Arbitrary<Double> prices = Arbitraries.doubles().between(1.0, 10000.0);
        Arbitrary<Long> volumes = Arbitraries.longs().between(0, 100_000);
        // Offsets in seconds within the 1-minute period [0, 59]
        Arbitrary<Integer> offsets = Arbitraries.integers().between(0, 59);

        Arbitrary<Tick> tickArb = Combinators.combine(prices, volumes, offsets)
                .as((price, volume, offsetSec) -> new Tick(
                        price,
                        volume,
                        BASE_TIME.plusSeconds(offsetSec)
                ));

        return tickArb.list().ofMinSize(1).ofMaxSize(50)
                .map(ticks -> {
                    // Sort by timestamp to simulate realistic tick arrival order
                    ticks.sort((a, b) -> a.timestamp().compareTo(b.timestamp()));
                    return ticks;
                });
    }

    record Tick(double price, long volume, ZonedDateTime timestamp) {}
}
