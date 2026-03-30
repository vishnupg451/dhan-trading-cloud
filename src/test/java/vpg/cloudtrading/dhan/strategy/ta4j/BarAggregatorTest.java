package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ta4j.core.Bar;

class BarAggregatorTest {

    private static final ZonedDateTime BASE_TIME =
            ZonedDateTime.of(2025, 1, 15, 9, 30, 0, 0, ZoneId.of("Asia/Kolkata"));

    private BarAggregator aggregator;

    @BeforeEach
    void setUp() {
        aggregator = new BarAggregator(Duration.ofMinutes(1));
    }

    @Test
    void firstTickStartsNewPeriodAndReturnsEmpty() {
        Optional<Bar> result = aggregator.addTick(100.0, 500, BASE_TIME);
        assertThat(result).isEmpty();
        assertThat(aggregator.hasOpenBar()).isTrue();
    }

    @Test
    void ticksWithinPeriodReturnEmpty() {
        aggregator.addTick(100.0, 500, BASE_TIME);
        Optional<Bar> result = aggregator.addTick(101.0, 300, BASE_TIME.plusSeconds(30));
        assertThat(result).isEmpty();
    }

    @Test
    void tickBeyondPeriodClosesBarAndReturnsIt() {
        aggregator.addTick(100.0, 500, BASE_TIME);
        aggregator.addTick(105.0, 300, BASE_TIME.plusSeconds(20));
        aggregator.addTick(98.0, 200, BASE_TIME.plusSeconds(40));
        aggregator.addTick(102.0, 100, BASE_TIME.plusSeconds(55));

        // This tick is at 1m5s — beyond the 1m period
        Optional<Bar> result = aggregator.addTick(110.0, 400, BASE_TIME.plusSeconds(65));

        assertThat(result).isPresent();
        Bar bar = result.get();
        assertThat(bar.getOpenPrice().doubleValue()).isCloseTo(100.0, within(0.001));
        assertThat(bar.getHighPrice().doubleValue()).isCloseTo(105.0, within(0.001));
        assertThat(bar.getLowPrice().doubleValue()).isCloseTo(98.0, within(0.001));
        assertThat(bar.getClosePrice().doubleValue()).isCloseTo(102.0, within(0.001));
        assertThat(bar.getVolume().doubleValue()).isCloseTo(1100.0, within(0.001)); // 500+300+200+100
    }

    @Test
    void barEndTimeIsPeriodStartPlusBarPeriod() {
        aggregator.addTick(100.0, 500, BASE_TIME);
        Optional<Bar> result = aggregator.addTick(101.0, 300, BASE_TIME.plusMinutes(2));

        assertThat(result).isPresent();
        Bar bar = result.get();
        assertThat(bar.getEndTime()).isEqualTo(BASE_TIME.plus(Duration.ofMinutes(1)).toInstant());
    }

    @Test
    void forceCloseReturnsPartialBar() {
        aggregator.addTick(100.0, 500, BASE_TIME);
        aggregator.addTick(103.0, 200, BASE_TIME.plusSeconds(10));

        Optional<Bar> result = aggregator.forceClose(BASE_TIME.plusSeconds(30));

        assertThat(result).isPresent();
        Bar bar = result.get();
        assertThat(bar.getOpenPrice().doubleValue()).isCloseTo(100.0, within(0.001));
        assertThat(bar.getHighPrice().doubleValue()).isCloseTo(103.0, within(0.001));
        assertThat(bar.getLowPrice().doubleValue()).isCloseTo(100.0, within(0.001));
        assertThat(bar.getClosePrice().doubleValue()).isCloseTo(103.0, within(0.001));
        assertThat(bar.getVolume().doubleValue()).isCloseTo(700.0, within(0.001));
    }

    @Test
    void forceCloseResetsState() {
        aggregator.addTick(100.0, 500, BASE_TIME);
        aggregator.forceClose(BASE_TIME.plusSeconds(30));

        assertThat(aggregator.hasOpenBar()).isFalse();
    }

    @Test
    void forceCloseWithNoTicksReturnsEmpty() {
        Optional<Bar> result = aggregator.forceClose(BASE_TIME);
        assertThat(result).isEmpty();
    }

    @Test
    void singleTickBarHasEqualOHLC() {
        aggregator.addTick(100.0, 500, BASE_TIME);
        Optional<Bar> result = aggregator.addTick(101.0, 300, BASE_TIME.plusMinutes(2));

        assertThat(result).isPresent();
        Bar bar = result.get();
        assertThat(bar.getOpenPrice().doubleValue()).isCloseTo(100.0, within(0.001));
        assertThat(bar.getHighPrice().doubleValue()).isCloseTo(100.0, within(0.001));
        assertThat(bar.getLowPrice().doubleValue()).isCloseTo(100.0, within(0.001));
        assertThat(bar.getClosePrice().doubleValue()).isCloseTo(100.0, within(0.001));
        assertThat(bar.getVolume().doubleValue()).isCloseTo(500.0, within(0.001));
    }

    @Test
    void supports5SecondBarPeriod() {
        BarAggregator fiveSecAgg = new BarAggregator(Duration.ofSeconds(5));
        fiveSecAgg.addTick(100.0, 100, BASE_TIME);
        Optional<Bar> result = fiveSecAgg.addTick(101.0, 200, BASE_TIME.plusSeconds(6));

        assertThat(result).isPresent();
        assertThat(result.get().getTimePeriod()).isEqualTo(Duration.ofSeconds(5));
    }

    @Test
    void supports15MinuteBarPeriod() {
        BarAggregator fifteenMinAgg = new BarAggregator(Duration.ofMinutes(15));
        fifteenMinAgg.addTick(100.0, 100, BASE_TIME);
        Optional<Bar> result = fifteenMinAgg.addTick(101.0, 200, BASE_TIME.plusMinutes(16));

        assertThat(result).isPresent();
        assertThat(result.get().getTimePeriod()).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void zeroVolumeTickIsAccepted() {
        aggregator.addTick(100.0, 0, BASE_TIME);
        aggregator.addTick(101.0, 500, BASE_TIME.plusSeconds(10));
        Optional<Bar> result = aggregator.addTick(102.0, 100, BASE_TIME.plusMinutes(2));

        assertThat(result).isPresent();
        assertThat(result.get().getVolume().doubleValue()).isCloseTo(500.0, within(0.001));
    }

    @Test
    void nullBarPeriodThrows() {
        assertThatThrownBy(() -> new BarAggregator(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void zeroBarPeriodThrows() {
        assertThatThrownBy(() -> new BarAggregator(Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void nullTimestampThrows() {
        assertThatThrownBy(() -> aggregator.addTick(100.0, 500, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void consecutiveBarPeriodsWork() {
        // First period
        aggregator.addTick(100.0, 500, BASE_TIME);
        aggregator.addTick(105.0, 300, BASE_TIME.plusSeconds(30));

        // Second period starts — closes first bar
        Optional<Bar> first = aggregator.addTick(110.0, 400, BASE_TIME.plusMinutes(1).plusSeconds(5));
        assertThat(first).isPresent();
        assertThat(first.get().getOpenPrice().doubleValue()).isCloseTo(100.0, within(0.001));

        // Third period starts — closes second bar
        Optional<Bar> second = aggregator.addTick(115.0, 200, BASE_TIME.plusMinutes(2).plusSeconds(10));
        assertThat(second).isPresent();
        assertThat(second.get().getOpenPrice().doubleValue()).isCloseTo(110.0, within(0.001));
    }

    @Test
    void getBarPeriodReturnsConfiguredDuration() {
        assertThat(aggregator.getBarPeriod()).isEqualTo(Duration.ofMinutes(1));
    }
}
