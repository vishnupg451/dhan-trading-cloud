package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.Optional;

import org.ta4j.core.Bar;
import org.ta4j.core.BaseBarSeriesBuilder;
import org.ta4j.core.num.DecimalNum;
import org.ta4j.core.num.Num;

/**
 * Aggregates tick-level data (price, volume, timestamp) into configurable
 * time-period bars. Supports bar periods: 5s, 15s, 30s, 1m, 5m, 15m.
 *
 * <p>Tracks OHLCV: open = first tick price, high = max price, low = min price,
 * close = last tick price, volume = sum of all tick volumes.</p>
 */
public class BarAggregator {

    private final Duration barPeriod;

    private Num open;
    private Num high;
    private Num low;
    private Num close;
    private Num volume;
    private ZonedDateTime periodStart;

    public BarAggregator(Duration barPeriod) {
        if (barPeriod == null || barPeriod.isZero() || barPeriod.isNegative()) {
            throw new IllegalArgumentException("barPeriod must be a positive duration");
        }
        this.barPeriod = barPeriod;
    }

    /**
     * Adds a tick to the current bar period. If the tick's timestamp falls beyond
     * the current period, the current bar is closed and returned, and a new period
     * begins with this tick.
     *
     * @param price     the tick price
     * @param tickVolume the tick volume
     * @param timestamp the tick timestamp
     * @return an Optional containing the completed Bar if the period closed,
     *         or empty if the tick was absorbed into the current period
     */
    public Optional<Bar> addTick(double price, long tickVolume, ZonedDateTime timestamp) {
        if (timestamp == null) {
            throw new IllegalArgumentException("timestamp must not be null");
        }

        Num priceNum = DecimalNum.valueOf(price);
        Num volNum = DecimalNum.valueOf(tickVolume);

        // First tick ever — start a new period
        if (periodStart == null) {
            startNewPeriod(priceNum, volNum, timestamp);
            return Optional.empty();
        }

        ZonedDateTime periodEnd = periodStart.plus(barPeriod);

        // Tick falls within the current period — update OHLCV
        if (timestamp.isBefore(periodEnd)) {
            updateCurrentBar(priceNum, volNum);
            return Optional.empty();
        }

        // Tick is beyond the current period — close the bar and start a new one
        Bar completedBar = buildBar();
        startNewPeriod(priceNum, volNum, timestamp);
        return Optional.of(completedBar);
    }

    /**
     * Forces the current partial bar to close, regardless of whether the
     * period has elapsed. Useful for end-of-day or shutdown scenarios.
     *
     * @param timestamp the timestamp to use as reference (not used for bar endTime,
     *                  which is always periodStart + barPeriod)
     * @return an Optional containing the partial Bar, or empty if no ticks
     *         have been received
     */
    public Optional<Bar> forceClose(ZonedDateTime timestamp) {
        if (periodStart == null) {
            return Optional.empty();
        }
        Bar bar = buildBar();
        reset();
        return Optional.of(bar);
    }

    /**
     * Returns the configured bar period duration.
     */
    public Duration getBarPeriod() {
        return barPeriod;
    }

    /**
     * Returns whether the aggregator currently has an open (in-progress) bar.
     */
    public boolean hasOpenBar() {
        return periodStart != null;
    }

    private void startNewPeriod(Num priceNum, Num volNum, ZonedDateTime timestamp) {
        this.periodStart = timestamp;
        this.open = priceNum;
        this.high = priceNum;
        this.low = priceNum;
        this.close = priceNum;
        this.volume = volNum;
    }

    private void updateCurrentBar(Num priceNum, Num volNum) {
        if (priceNum.isGreaterThan(high)) {
            high = priceNum;
        }
        if (priceNum.isLessThan(low)) {
            low = priceNum;
        }
        close = priceNum;
        volume = volume.plus(volNum);
    }

    private Bar buildBar() {
        // Use a temporary series builder to access the bar builder API
        var tempSeries = new BaseBarSeriesBuilder().withName("aggregator-temp").build();
        return tempSeries.barBuilder()
                .timePeriod(barPeriod)
                .endTime(periodStart.plus(barPeriod).toInstant())
                .openPrice(open)
                .highPrice(high)
                .lowPrice(low)
                .closePrice(close)
                .volume(volume)
                .build();
    }

    private void reset() {
        periodStart = null;
        open = null;
        high = null;
        low = null;
        close = null;
        volume = null;
    }
}
