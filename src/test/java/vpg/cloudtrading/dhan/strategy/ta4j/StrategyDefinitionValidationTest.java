package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 2: Required Field Validation Rejects Incomplete Definitions
 *
 * For any valid StrategyDefinition and any single required field
 * (strategyId, strategyName, indicators, entryRules, entryComposition,
 * exitRules, exitComposition, orderConfig, riskManagement, universe),
 * removing that field and submitting the definition SHALL result in a
 * validation failure identifying the missing field.
 *
 * Validates: Requirements 2.1, 2.2, 2.6, 2.7
 */
class StrategyDefinitionValidationTest {

    private final StrategyDefinitionValidator validator;

    StrategyDefinitionValidationTest() {
        IndicatorRegistry indicatorRegistry = new IndicatorRegistry();
        RuleRegistry ruleRegistry = new RuleRegistry();
        new IndicatorRegistrationConfig(indicatorRegistry, null).registerAllIndicators();
        new RuleRegistrationConfig(ruleRegistry).registerAllRules();
        this.validator = new StrategyDefinitionValidator(indicatorRegistry, ruleRegistry);
    }

    /**
     * Enum representing each required field that can be nulled out.
     */
    enum RequiredField {
        STRATEGY_ID("strategyId"),
        STRATEGY_NAME("strategyName"),
        INDICATORS("indicators"),
        ENTRY_RULES("entryRules"),
        ENTRY_COMPOSITION("entryComposition"),
        EXIT_RULES("exitRules"),
        EXIT_COMPOSITION("exitComposition"),
        ORDER_CONFIG("orderConfig"),
        RISK_MANAGEMENT("riskManagement"),
        UNIVERSE("universe");

        final String fieldName;

        RequiredField(String fieldName) {
            this.fieldName = fieldName;
        }
    }

    @Property(tries = 100)
    void removingAnyRequiredFieldCausesValidationFailure(
            @ForAll("validStrategyDefinitions") StrategyDefinition valid,
            @ForAll("requiredFields") RequiredField field) {

        StrategyDefinition broken = removeField(valid, field);
        ValidationResult result = validator.validate(broken);

        assertThat(result.valid())
                .as("Removing '%s' should make validation fail", field.fieldName)
                .isFalse();

        assertThat(result.errors())
                .as("Errors should reference field '%s'", field.fieldName)
                .anyMatch(e -> e.field().contains(field.fieldName));
    }

    // --- Remove a single required field by setting it to null (or empty for lists/strings) ---

    private StrategyDefinition removeField(StrategyDefinition def, RequiredField field) {
        return switch (field) {
            case STRATEGY_ID -> new StrategyDefinition(
                    null, def.strategyName(), def.description(), def.barPeriod(),
                    def.indicators(), def.entryRules(), def.entryComposition(),
                    def.exitRules(), def.exitComposition(), def.orderConfig(),
                    def.riskManagement(), def.universe(), def.createdAt(), def.updatedAt());
            case STRATEGY_NAME -> new StrategyDefinition(
                    def.strategyId(), null, def.description(), def.barPeriod(),
                    def.indicators(), def.entryRules(), def.entryComposition(),
                    def.exitRules(), def.exitComposition(), def.orderConfig(),
                    def.riskManagement(), def.universe(), def.createdAt(), def.updatedAt());
            case INDICATORS -> new StrategyDefinition(
                    def.strategyId(), def.strategyName(), def.description(), def.barPeriod(),
                    null, def.entryRules(), def.entryComposition(),
                    def.exitRules(), def.exitComposition(), def.orderConfig(),
                    def.riskManagement(), def.universe(), def.createdAt(), def.updatedAt());
            case ENTRY_RULES -> new StrategyDefinition(
                    def.strategyId(), def.strategyName(), def.description(), def.barPeriod(),
                    def.indicators(), null, def.entryComposition(),
                    def.exitRules(), def.exitComposition(), def.orderConfig(),
                    def.riskManagement(), def.universe(), def.createdAt(), def.updatedAt());
            case ENTRY_COMPOSITION -> new StrategyDefinition(
                    def.strategyId(), def.strategyName(), def.description(), def.barPeriod(),
                    def.indicators(), def.entryRules(), null,
                    def.exitRules(), def.exitComposition(), def.orderConfig(),
                    def.riskManagement(), def.universe(), def.createdAt(), def.updatedAt());
            case EXIT_RULES -> new StrategyDefinition(
                    def.strategyId(), def.strategyName(), def.description(), def.barPeriod(),
                    def.indicators(), def.entryRules(), def.entryComposition(),
                    null, def.exitComposition(), def.orderConfig(),
                    def.riskManagement(), def.universe(), def.createdAt(), def.updatedAt());
            case EXIT_COMPOSITION -> new StrategyDefinition(
                    def.strategyId(), def.strategyName(), def.description(), def.barPeriod(),
                    def.indicators(), def.entryRules(), def.entryComposition(),
                    def.exitRules(), null, def.orderConfig(),
                    def.riskManagement(), def.universe(), def.createdAt(), def.updatedAt());
            case ORDER_CONFIG -> new StrategyDefinition(
                    def.strategyId(), def.strategyName(), def.description(), def.barPeriod(),
                    def.indicators(), def.entryRules(), def.entryComposition(),
                    def.exitRules(), def.exitComposition(), null,
                    def.riskManagement(), def.universe(), def.createdAt(), def.updatedAt());
            case RISK_MANAGEMENT -> new StrategyDefinition(
                    def.strategyId(), def.strategyName(), def.description(), def.barPeriod(),
                    def.indicators(), def.entryRules(), def.entryComposition(),
                    def.exitRules(), def.exitComposition(), def.orderConfig(),
                    null, def.universe(), def.createdAt(), def.updatedAt());
            case UNIVERSE -> new StrategyDefinition(
                    def.strategyId(), def.strategyName(), def.description(), def.barPeriod(),
                    def.indicators(), def.entryRules(), def.entryComposition(),
                    def.exitRules(), def.exitComposition(), def.orderConfig(),
                    def.riskManagement(), null, def.createdAt(), def.updatedAt());
        };
    }

    // --- Arbitrary providers ---

    @Provide
    Arbitrary<RequiredField> requiredFields() {
        return Arbitraries.of(RequiredField.values());
    }

    @Provide
    Arbitrary<StrategyDefinition> validStrategyDefinitions() {
        // Two-stage combine (jqwik max 8 params per combine)
        Arbitrary<Part1> part1 = Combinators.combine(
                strategyIds(),
                strategyNames(),
                descriptions(),
                barPeriods(),
                indicatorLists(),
                ruleLists("entry"),
                compositionExpressions("entry"),
                ruleLists("exit")
        ).as(Part1::new);

        Arbitrary<Part2> part2 = Combinators.combine(
                compositionExpressions("exit"),
                orderConfigs(),
                riskManagements(),
                universeLists(),
                localDateTimes(),
                localDateTimes()
        ).as(Part2::new);

        return Combinators.combine(part1, part2).as((p1, p2) ->
                new StrategyDefinition(
                        p1.strategyId, p1.strategyName, p1.description, p1.barPeriod,
                        p1.indicators, p1.entryRules, p1.entryComposition, p1.exitRules,
                        p2.exitComposition, p2.orderConfig, p2.riskManagement,
                        p2.universe, p2.createdAt, p2.updatedAt));
    }

    // --- Intermediate records ---

    private record Part1(
            String strategyId, String strategyName, String description, String barPeriod,
            List<IndicatorDefinition> indicators, List<RuleDefinition> entryRules,
            String entryComposition, List<RuleDefinition> exitRules) {}

    private record Part2(
            String exitComposition, OrderConfig orderConfig, RiskManagement riskManagement,
            List<String> universe, LocalDateTime createdAt, LocalDateTime updatedAt) {}

    // --- Leaf arbitraries ---

    private Arbitrary<String> strategyIds() {
        return Arbitraries.strings().alpha().ofMinLength(3).ofMaxLength(15)
                .map(s -> s.toLowerCase() + "-v1");
    }

    private Arbitrary<String> strategyNames() {
        return Arbitraries.strings().alpha().ofMinLength(3).ofMaxLength(20);
    }

    private Arbitrary<String> descriptions() {
        return Arbitraries.strings().ascii().ofMinLength(0).ofMaxLength(50);
    }

    private Arbitrary<String> barPeriods() {
        return Arbitraries.of("5s", "15s", "30s", "1m", "5m", "15m");
    }

    /**
     * Generates a list of valid indicators that use only registered types
     * and built-in sources. Rules reference these indicator IDs via "left"/"right".
     */
    private Arbitrary<List<IndicatorDefinition>> indicatorLists() {
        // Fixed indicator set that always passes validation
        return Arbitraries.integers().between(1, 3).map(n -> {
            if (n == 1) {
                return List.of(
                        new IndicatorDefinition("sma1", "SMA", Map.of("period", 14), "CLOSE"));
            } else if (n == 2) {
                return List.of(
                        new IndicatorDefinition("sma1", "SMA", Map.of("period", 14), "CLOSE"),
                        new IndicatorDefinition("rsi1", "RSI", Map.of("period", 14), "CLOSE"));
            } else {
                return List.of(
                        new IndicatorDefinition("sma1", "SMA", Map.of("period", 14), "CLOSE"),
                        new IndicatorDefinition("rsi1", "RSI", Map.of("period", 14), "CLOSE"),
                        new IndicatorDefinition("obv1", "OBV", Map.of(), null));
            }
        });
    }

    /**
     * Generates rule lists that reference only built-in sources (CLOSE, HIGH, LOW)
     * or the indicator IDs from indicatorLists (sma1, rsi1).
     */
    private Arbitrary<List<RuleDefinition>> ruleLists(String prefix) {
        return Arbitraries.integers().between(1, 2).map(n -> {
            if (n == 1) {
                return List.of(new RuleDefinition(
                        prefix + "1", "CROSSED_UP", Map.of("left", "CLOSE", "right", "sma1")));
            } else {
                return List.of(
                        new RuleDefinition(prefix + "1", "CROSSED_UP", Map.of("left", "CLOSE", "right", "sma1")),
                        new RuleDefinition(prefix + "2", "OVER", Map.of("left", "CLOSE", "right", "HIGH")));
            }
        });
    }

    private Arbitrary<String> compositionExpressions(String prefix) {
        return Arbitraries.of(
                prefix + "1",
                prefix + "1 AND " + prefix + "2",
                prefix + "1 OR " + prefix + "2");
    }

    private Arbitrary<OrderConfig> orderConfigs() {
        return Combinators.combine(
                Arbitraries.integers().between(1, 500),
                Arbitraries.of("MARKET", "LIMIT"),
                Arbitraries.of("INTRADAY", "CNC", "MARGIN"),
                Arbitraries.of("NSE_EQ", "BSE_EQ", "NSE_FNO")
        ).as(OrderConfig::new);
    }

    private Arbitrary<RiskManagement> riskManagements() {
        return Combinators.combine(
                Arbitraries.doubles().between(0.5, 10.0).map(d -> Math.round(d * 100.0) / 100.0),
                Arbitraries.doubles().between(0.5, 5.0).map(d -> Math.round(d * 100.0) / 100.0),
                Arbitraries.of("15:15", "15:00", "14:30")
        ).as(RiskManagement::new);
    }

    private Arbitrary<List<String>> universeLists() {
        return Arbitraries.strings().numeric().ofMinLength(4).ofMaxLength(6)
                .list().ofMinSize(1).ofMaxSize(3);
    }

    private Arbitrary<LocalDateTime> localDateTimes() {
        return Arbitraries.longs()
                .between(
                        LocalDateTime.of(2024, 1, 1, 0, 0).toEpochSecond(ZoneOffset.UTC),
                        LocalDateTime.of(2026, 12, 31, 23, 59).toEpochSecond(ZoneOffset.UTC))
                .map(epoch -> LocalDateTime.ofEpochSecond(epoch, 0, ZoneOffset.UTC));
    }
}
