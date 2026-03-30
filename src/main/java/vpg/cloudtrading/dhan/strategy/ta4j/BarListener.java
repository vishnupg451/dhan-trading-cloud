package vpg.cloudtrading.dhan.strategy.ta4j;

import org.ta4j.core.Bar;

/**
 * Functional interface for receiving bar-added notifications from the
 * {@link MarketDataBridge}. Strategy engines implement this to react
 * to completed bars without the bridge depending on a concrete engine class.
 */
@FunctionalInterface
public interface BarListener {

    /**
     * Called when a new bar has been completed and appended to the bar series
     * for the given instrument.
     *
     * @param instrumentToken the instrument identifier
     * @param bar             the completed bar
     */
    void onBarAdded(String instrumentToken, Bar bar);
}
