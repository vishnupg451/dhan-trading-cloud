package vpg.cloudtrading.dhan.strategy.ta4j;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import net.jqwik.api.*;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

/**
 * Property 1: Strategy Definition JSON Round-Trip
 *
 * For any valid StrategyDefinition object, serializing to JSON via Jackson
 * and deserializing back produces an equivalent object with all fields preserved.
 *
 * Validates: Requirements 9.6, 8.1, 8.2
 */
class StrategyDefinitionRoundTripTest {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule());

    @Property(tries = 100)
    void strategyDefinitionSurvivesJsonRoundTrip(
            @ForAll("validStrategyDefinitions") StrategyDefinition original) throws Exception {

        String json = MAPPER.writeValueAsString(original);
        StrategyDefinition deserialized = MAPPER.readValue(json, StrategyDefinition.class);

        assert original.equals(deserialized) :
                "Round-trip failed.\nOriginal:     " + original +
                "\nDeserialized: " + deserialized;
    }

    @Provide
    Arbitrary<StrategyDefinition> validStrategyDefinitions() {
        // jqwik combine() supports max 8 params, so we build in two stages
        Arbitrary<StrategyDefinitionPart1> part1 = Combinators.combine(
                strategyIds(),
                strategyNames(),
                descriptions(),
                barPeriods(),
                indicatorLists(),
                ruleLists(),
                compositionExpressions(),
                ruleLists()
        ).as(StrategyDefinitionPart1::new);

        Arbitrary<StrategyDefinitionPart2> part2 = Combinators.combine(
                compositionExpressions(),
                orderConfigs(),
                riskManagements(),
                universeLists(),
                localDateTimes(),
                localDateTimes()
        ).as(StrategyDefinitionPart2::new);

        return Combinators.combine(part1, part2).as((p1, p2) ->
                new StrategyDefinition(
                        p1.strategyId, p1.strategyName, p1.description, p1.barPeriod,
                        p1.indicators, p1.entryRules, p1.entryComposition, p1.exitRules,
                        p2.exitComposition, p2.orderConfig, p2.riskManagement,
                        p2.universe, p2.createdAt, p2.updatedAt
                ));
    }

    // --- Intermediate records for two-stage combine ---

    private record StrategyDefinitionPart1(
            String strategyId, String strategyName, String description, String barPeriod,
            List<IndicatorDefinition> indicators, List<RuleDefinition> entryRules,
            String entryComposition, List<RuleDefinition> exitRules
    ) {}

    private record StrategyDefinitionPart2(
            String exitComposition, OrderConfig orderConfig, RiskManagement riskManagement,
            List<String> universe, LocalDateTime createdAt, LocalDateTime updatedAt
    ) {}

    // --- Arbitrary providers ---

    private Arbitrary<String> strategyIds() {
        return Arbitraries.strings().alpha().ofMinLength(3).ofMaxLength(20)
                .map(s -> s.toLowerCase() + "-v1");
    }

    private Arbitrary<String> strategyNames() {
        return Arbitraries.strings().alpha().ofMinLength(3).ofMaxLength(30);
    }

    private Arbitrary<String> descriptions() {
        return Arbitraries.strings().ascii().ofMinLength(0).ofMaxLength(100);
    }

    private Arbitrary<String> barPeriods() {
        return Arbitraries.of("5s", "15s", "30s", "1m", "5m", "15m");
    }

    private Arbitrary<List<IndicatorDefinition>> indicatorLists() {
        return indicatorDefinitions().list().ofMinSize(1).ofMaxSize(5);
    }

    private Arbitrary<IndicatorDefinition> indicatorDefinitions() {
        return Combinators.combine(
                Arbitraries.strings().alpha().ofMinLength(2).ofMaxLength(10),
                Arbitraries.of("SMA", "EMA", "RSI", "VWAP", "OBV", "MACD", "ATR", "CCI"),
                indicatorParams(),
                Arbitraries.of("CLOSE", "OPEN", "HIGH", "LOW", "VOLUME").injectNull(0.3)
        ).as(IndicatorDefinition::new);
    }

    /**
     * Params maps use only JSON round-trip safe types.
     * Jackson deserializes small numbers as Integer, so we use Integer values.
     * Doubles are rounded to avoid floating-point precision drift.
     */
    private Arbitrary<Map<String, Object>> indicatorParams() {
        Arbitrary<String> keys = Arbitraries.of("period", "multiplier", "factor", "length");
        Arbitrary<Object> values = Arbitraries.<Object>oneOf(
                Arbitraries.integers().between(1, 200).map(i -> (Object) i),
                Arbitraries.doubles().between(0.1, 10.0)
                        .map(d -> Math.round(d * 100.0) / 100.0)
                        .map(d -> (Object) d)
        );
        return Arbitraries.maps(keys, values).ofMinSize(0).ofMaxSize(3);
    }

    private Arbitrary<List<RuleDefinition>> ruleLists() {
        return ruleDefinitions().list().ofMinSize(1).ofMaxSize(4);
    }

    private Arbitrary<RuleDefinition> ruleDefinitions() {
        return Combinators.combine(
                Arbitraries.strings().alpha().ofMinLength(2).ofMaxLength(12),
                Arbitraries.of("CROSSED_UP", "CROSSED_DOWN", "OVER", "UNDER", "STOP_LOSS"),
                ruleParams()
        ).as(RuleDefinition::new);
    }

    private Arbitrary<Map<String, Object>> ruleParams() {
        Arbitrary<String> keys = Arbitraries.of("left", "right", "threshold");
        Arbitrary<Object> values = Arbitraries.<Object>oneOf(
                Arbitraries.strings().alpha().ofMinLength(2).ofMaxLength(10).map(s -> (Object) s),
                Arbitraries.integers().between(1, 100).map(i -> (Object) i),
                Arbitraries.doubles().between(0.1, 99.9)
                        .map(d -> Math.round(d * 100.0) / 100.0)
                        .map(d -> (Object) d)
        );
        return Arbitraries.maps(keys, values).ofMinSize(1).ofMaxSize(3);
    }

    private Arbitrary<String> compositionExpressions() {
        return Arbitraries.of(
                "rule1", "rule1 AND rule2", "rule1 OR rule2",
                "NOT rule1", "(rule1 AND rule2) OR rule3"
        );
    }

    private Arbitrary<OrderConfig> orderConfigs() {
        return Combinators.combine(
                Arbitraries.integers().between(1, 1000),
                Arbitraries.of("MARKET", "LIMIT"),
                Arbitraries.of("INTRADAY", "CNC", "MARGIN"),
                Arbitraries.of("NSE_EQ", "BSE_EQ", "NSE_FNO")
        ).as(OrderConfig::new);
    }

    private Arbitrary<RiskManagement> riskManagements() {
        return Combinators.combine(
                Arbitraries.doubles().between(0.5, 10.0)
                        .map(d -> Math.round(d * 100.0) / 100.0),
                Arbitraries.doubles().between(0.5, 5.0)
                        .map(d -> Math.round(d * 100.0) / 100.0),
                Arbitraries.of("15:15", "15:00", "14:30", "15:25")
        ).as(RiskManagement::new);
    }

    private Arbitrary<List<String>> universeLists() {
        return Arbitraries.strings().numeric().ofMinLength(4).ofMaxLength(6)
                .list().ofMinSize(1).ofMaxSize(5);
    }

    /**
     * LocalDateTime truncated to seconds to avoid nanosecond precision
     * differences during JSON round-trip.
     */
    private Arbitrary<LocalDateTime> localDateTimes() {
        return Arbitraries.longs()
                .between(
                        LocalDateTime.of(2024, 1, 1, 0, 0).toEpochSecond(ZoneOffset.UTC),
                        LocalDateTime.of(2026, 12, 31, 23, 59).toEpochSecond(ZoneOffset.UTC)
                )
                .map(epoch -> LocalDateTime.ofEpochSecond(epoch, 0, ZoneOffset.UTC));
    }
}
