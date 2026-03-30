package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;

import vpg.cloudtrading.dhan.strategy.StrategyConfig;

/**
 * Shared test utilities for Ta4jStrategyEngine property and unit tests.
 */
final class EngineTestHelper {

    static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    static final String CLIENT_ID = "test-client";
    static final String INSTRUMENT = "11536";

    private EngineTestHelper() {}

    /**
     * Creates a minimal valid StrategyDefinition with a simple SMA crossover strategy.
     * Entry: CLOSE crosses above SMA(5)
     * Exit: CLOSE crosses below SMA(5)
     */
    static StrategyDefinition simpleSmaCrossoverDefinition(String strategyId) {
        return simpleSmaCrossoverDefinition(strategyId, null);
    }

    static StrategyDefinition simpleSmaCrossoverDefinition(String strategyId, RiskManagement risk) {
        List<IndicatorDefinition> indicators = List.of(
            new IndicatorDefinition("sma5", "SMA", Map.of("period", 5), "CLOSE")
        );

        List<RuleDefinition> entryRules = List.of(
            new RuleDefinition("entry_cross_up", "CROSSED_UP", Map.of("left", "CLOSE", "right", "sma5"))
        );

        List<RuleDefinition> exitRules = List.of(
            new RuleDefinition("exit_cross_down", "CROSSED_DOWN", Map.of("left", "CLOSE", "right", "sma5"))
        );

        OrderConfig orderConfig = new OrderConfig(10, "MARKET", "INTRADAY", "NSE_EQ");
        RiskManagement riskMgmt = risk != null ? risk : new RiskManagement(null, null, null);

        return new StrategyDefinition(
            strategyId, "Test SMA Crossover", "Test strategy",
            "1m", indicators, entryRules, "entry_cross_up",
            exitRules, "exit_cross_down",
            orderConfig, riskMgmt,
            List.of(INSTRUMENT),
            LocalDateTime.now(), LocalDateTime.now()
        );
    }

    /**
     * Creates a StrategyConfig for testing.
     */
    static StrategyConfig testConfig() {
        return new StrategyConfig(CLIENT_ID, "test-strategy", List.of(INSTRUMENT));
    }

    /**
     * Builds a BarSeries with the given close prices. OHLV are derived from close.
     */
    static BarSeries buildBarSeries(double... closePrices) {
        BarSeries series = new BaseBarSeriesBuilder().withName("test-series").build();
        ZonedDateTime time = ZonedDateTime.of(2025, 1, 15, 9, 30, 0, 0, IST);

        for (double close : closePrices) {
            series.barBuilder()
                    .timePeriod(Duration.ofMinutes(1))
                    .endTime(time.toInstant())
                    .openPrice(close)
                    .highPrice(close + 1)
                    .lowPrice(close - 1)
                    .closePrice(close)
                    .volume(1000.0)
                    .add();
            time = time.plusMinutes(1);
        }
        return series;
    }

    /**
     * Creates a fully wired IndicatorRegistry with standard registrations.
     */
    static IndicatorRegistry createIndicatorRegistry() {
        IndicatorRegistry registry = new IndicatorRegistry();
        IndicatorRegistrationConfig config = new IndicatorRegistrationConfig(registry, null);
        config.registerAllIndicators();
        return registry;
    }

    /**
     * Creates a fully wired RuleRegistry with standard registrations.
     */
    static RuleRegistry createRuleRegistry() {
        RuleRegistry registry = new RuleRegistry();
        RuleRegistrationConfig config = new RuleRegistrationConfig(registry);
        config.registerAllRules();
        return registry;
    }
}
