package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;
import org.ta4j.core.Indicator;
import org.ta4j.core.num.Num;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 4: Indicator Chaining Preserves Dependency Order
 *
 * For any valid acyclic chain of IndicatorDefinition objects where indicator B
 * references indicator A's ID as its source, instantiating the indicators SHALL
 * produce indicator B that uses indicator A's output values, and the instantiation
 * SHALL succeed without error.
 *
 * **Validates: Requirements 2.3**
 */
class IndicatorChainingTest {

    private final IndicatorRegistry indicatorRegistry;
    private final RuleRegistry ruleRegistry;
    private final StrategyDefinitionValidator validator;

    IndicatorChainingTest() {
        this.indicatorRegistry = new IndicatorRegistry();
        this.ruleRegistry = new RuleRegistry();
        new IndicatorRegistrationConfig(indicatorRegistry, null).registerAllIndicators();
        new RuleRegistrationConfig(ruleRegistry).registerAllRules();
        this.validator = new StrategyDefinitionValidator(indicatorRegistry, ruleRegistry);
    }

    /**
     * **Validates: Requirements 2.3**
     *
     * For any valid acyclic indicator chain, validation passes and all indicators
     * in the chain can be instantiated successfully via the IndicatorRegistry.
     */
    @Property(tries = 100)
    void validAcyclicIndicatorChainsPassValidationAndInstantiate(
            @ForAll("validIndicatorChains") List<IndicatorDefinition> chain) {

        // 1. Wrap chain in a full valid StrategyDefinition and validate
        StrategyDefinition definition = wrapInValidDefinition(chain);
        ValidationResult result = validator.validate(definition);

        assertThat(result.valid())
                .as("Valid acyclic indicator chain should pass validation")
                .isTrue();
        assertThat(result.errors())
                .as("No validation errors expected for valid chain")
                .isEmpty();

        // 2. Instantiate indicators in chain order using IndicatorRegistry
        BarSeries series = createTestBarSeries();
        Map<String, Indicator<Num>> resolved = new LinkedHashMap<>();

        for (IndicatorDefinition ind : chain) {
            // Build params map: merge indicator's own params with source mapping
            Map<String, Object> params = new LinkedHashMap<>();
            if (ind.params() != null) {
                params.putAll(ind.params());
            }
            // The source field on IndicatorDefinition maps to the "source" param
            // used by resolvePriceSource in IndicatorRegistrationConfig
            if (ind.source() != null) {
                params.put("source", ind.source());
            }

            Indicator<Num> indicator = indicatorRegistry.createIndicator(
                    ind.type(), series, params, resolved);

            assertThat(indicator)
                    .as("Indicator '%s' (type=%s) should be instantiated successfully",
                            ind.id(), ind.type())
                    .isNotNull();

            resolved.put(ind.id(), indicator);
        }

        // 3. Verify chaining: each non-first indicator should be able to compute a value
        //    using the series data (getValue doesn't throw)
        int lastBarIndex = series.getEndIndex();
        for (Map.Entry<String, Indicator<Num>> entry : resolved.entrySet()) {
            Num value = entry.getValue().getValue(lastBarIndex);
            assertThat(value)
                    .as("Indicator '%s' should produce a non-null value", entry.getKey())
                    .isNotNull();
        }
    }

    // --- Arbitrary providers ---

    /**
     * Generates valid acyclic indicator chains of length 2-5.
     *
     * Strategy: The first indicator uses a built-in source (CLOSE) or no source (OBV).
     * Each subsequent indicator references the previous indicator's ID as its source.
     * All types are valid registered types that support chaining.
     */
    @Provide
    Arbitrary<List<IndicatorDefinition>> validIndicatorChains() {
        return Arbitraries.integers().between(2, 5).flatMap(chainLen -> {
            // First indicator: either OBV (no source) or SMA/RSI with CLOSE source
            Arbitrary<IndicatorDefinition> firstArb = Combinators.combine(
                    Arbitraries.of("OBV", "SMA", "RSI"),
                    Arbitraries.integers().between(5, 30)
            ).as((type, period) -> {
                if ("OBV".equals(type)) {
                    return new IndicatorDefinition("ind_0", "OBV", Map.of(), null);
                } else {
                    return new IndicatorDefinition("ind_0", type,
                            Map.of("period", period), "CLOSE");
                }
            });

            // Chainable types that accept a source indicator
            Arbitrary<String> chainableTypes = Arbitraries.of(
                    "SMA", "EMA", "WMA", "DOUBLE_EMA");
            Arbitrary<Integer> periods = Arbitraries.integers().between(5, 20);

            // Build the rest of the chain: each references the previous indicator
            return firstArb.flatMap(first -> {
                if (chainLen == 2) {
                    return Combinators.combine(chainableTypes, periods)
                            .as((type, period) -> {
                                List<IndicatorDefinition> chain = new ArrayList<>();
                                chain.add(first);
                                chain.add(new IndicatorDefinition("ind_1", type,
                                        Map.of("period", period), "ind_0"));
                                return chain;
                            });
                }
                // For chains of 3-5, generate the tail indicators
                Arbitrary<List<String>> tailTypes = chainableTypes.list().ofSize(chainLen - 1);
                Arbitrary<List<Integer>> tailPeriods = periods.list().ofSize(chainLen - 1);

                return Combinators.combine(tailTypes, tailPeriods).as((types, prds) -> {
                    List<IndicatorDefinition> chain = new ArrayList<>();
                    chain.add(first);
                    for (int i = 0; i < types.size(); i++) {
                        String id = "ind_" + (i + 1);
                        String source = "ind_" + i;
                        chain.add(new IndicatorDefinition(id, types.get(i),
                                Map.of("period", prds.get(i)), source));
                    }
                    return chain;
                });
            });
        });
    }

    // --- Helpers ---

    private BarSeries createTestBarSeries() {
        BarSeries series = new BaseBarSeriesBuilder().withName("test-series").build();
        Instant time = Instant.now().minus(Duration.ofDays(60));
        Random random = new Random(42);
        // Add enough bars for indicators with lookback periods (at least 50)
        for (int i = 0; i < 60; i++) {
            double close = 100 + random.nextDouble() * 50;
            double open = close + (random.nextDouble() - 0.5) * 5;
            double high = Math.max(open, close) + random.nextDouble() * 3;
            double low = Math.min(open, close) - random.nextDouble() * 3;
            double volume = 1000 + random.nextDouble() * 10000;
            series.barBuilder()
                    .timePeriod(Duration.ofMinutes(5))
                    .endTime(time.plus(Duration.ofMinutes(5L * (i + 1))))
                    .openPrice(open)
                    .highPrice(high)
                    .lowPrice(low)
                    .closePrice(close)
                    .volume(volume)
                    .add();
        }
        return series;
    }

    private StrategyDefinition wrapInValidDefinition(List<IndicatorDefinition> indicators) {
        // Use the first indicator ID in rule references
        String firstIndId = indicators.get(0).id();

        List<RuleDefinition> entryRules = List.of(
                new RuleDefinition("entry1", "CROSSED_UP",
                        Map.of("left", "CLOSE", "right", firstIndId)));
        List<RuleDefinition> exitRules = List.of(
                new RuleDefinition("exit1", "CROSSED_DOWN",
                        Map.of("left", "CLOSE", "right", firstIndId)));

        return new StrategyDefinition(
                "chain-test-strategy",
                "Chain Test Strategy",
                "Tests indicator chaining",
                "5m",
                indicators,
                entryRules,
                "entry1",
                exitRules,
                "exit1",
                new OrderConfig(10, "MARKET", "INTRADAY", "NSE_EQ"),
                new RiskManagement(2.0, 1.5, "15:15"),
                List.of("11536"),
                LocalDateTime.now(),
                LocalDateTime.now()
        );
    }
}
