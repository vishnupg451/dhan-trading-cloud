package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.LocalDateTime;
import java.util.ArrayList;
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
 * Property 7: Validation Rejects Invalid References and Parameters
 *
 * For any StrategyDefinition containing at least one of:
 * - an indicator source referencing a non-existent indicator ID and non-built-in source,
 * - a rule referencing a non-existent indicator ID,
 * - a missing required indicator parameter,
 * - an out-of-range parameter value,
 * - or an invalid orderConfig enum value
 * — validation SHALL return a non-empty list of errors with field-level detail.
 *
 * Validates: Requirements 9.2, 9.3, 9.4, 9.5, 8.6
 */
class ValidationRejectsInvalidRefsTest {

    private final StrategyDefinitionValidator validator;

    ValidationRejectsInvalidRefsTest() {
        IndicatorRegistry indicatorRegistry = new IndicatorRegistry();
        RuleRegistry ruleRegistry = new RuleRegistry();
        new IndicatorRegistrationConfig(indicatorRegistry, null).registerAllIndicators();
        new RuleRegistrationConfig(ruleRegistry).registerAllRules();
        this.validator = new StrategyDefinitionValidator(indicatorRegistry, ruleRegistry);
    }

    /**
     * Enum of defect types that can be injected into a valid definition.
     */
    enum DefectType {
        BAD_SOURCE_REF,
        BAD_RULE_REF,
        MISSING_REQUIRED_PARAM,
        OUT_OF_RANGE_PARAM,
        INVALID_ORDER_TYPE,
        INVALID_PRODUCT_TYPE,
        INVALID_EXCHANGE_SEGMENT
    }

    @Property(tries = 100)
    void definitionWithAnyDefectFailsValidationWithFieldDetail(
            @ForAll("defectedDefinitions") DefectedDefinition defected) {

        ValidationResult result = validator.validate(defected.definition());

        assertThat(result.valid())
                .as("Definition with defect %s should be invalid", defected.defectType())
                .isFalse();

        assertThat(result.errors())
                .as("Errors should be non-empty for defect %s", defected.defectType())
                .isNotEmpty();

        assertThat(result.errors())
                .as("At least one error should have a field path relevant to defect %s", defected.defectType())
                .anyMatch(e -> matchesDefectField(e, defected.defectType()));
    }

    /**
     * Checks that the error's field path is relevant to the injected defect type.
     */
    private boolean matchesDefectField(ValidationError error, DefectType defectType) {
        return switch (defectType) {
            case BAD_SOURCE_REF -> error.field().contains(".source");
            case BAD_RULE_REF -> error.field().contains(".params.left") || error.field().contains(".params.right");
            case MISSING_REQUIRED_PARAM -> error.field().contains(".params.");
            case OUT_OF_RANGE_PARAM -> error.field().contains(".params.") && error.message().contains("must be > 0");
            case INVALID_ORDER_TYPE -> error.field().contains("orderConfig.orderType");
            case INVALID_PRODUCT_TYPE -> error.field().contains("orderConfig.productType");
            case INVALID_EXCHANGE_SEGMENT -> error.field().contains("orderConfig.exchangeSegment");
        };
    }

    // --- Record to pair a defected definition with its defect type ---

    record DefectedDefinition(StrategyDefinition definition, DefectType defectType) {}

    // --- Arbitrary providers ---

    @Provide
    Arbitrary<DefectedDefinition> defectedDefinitions() {
        return Arbitraries.of(DefectType.values()).flatMap(this::defectedDefinitionFor);
    }

    private Arbitrary<DefectedDefinition> defectedDefinitionFor(DefectType defectType) {
        return switch (defectType) {
            case BAD_SOURCE_REF -> badSourceRefDefinitions().map(d -> new DefectedDefinition(d, defectType));
            case BAD_RULE_REF -> badRuleRefDefinitions().map(d -> new DefectedDefinition(d, defectType));
            case MISSING_REQUIRED_PARAM -> missingParamDefinitions().map(d -> new DefectedDefinition(d, defectType));
            case OUT_OF_RANGE_PARAM -> outOfRangeParamDefinitions().map(d -> new DefectedDefinition(d, defectType));
            case INVALID_ORDER_TYPE -> invalidOrderTypeDefinitions().map(d -> new DefectedDefinition(d, defectType));
            case INVALID_PRODUCT_TYPE -> invalidProductTypeDefinitions().map(d -> new DefectedDefinition(d, defectType));
            case INVALID_EXCHANGE_SEGMENT -> invalidExchangeSegmentDefinitions().map(d -> new DefectedDefinition(d, defectType));
        };
    }

    // --- Defect: Bad source reference ---

    private Arbitrary<StrategyDefinition> badSourceRefDefinitions() {
        return badSourceNames().map(badSource -> {
            StrategyDefinition base = validBase();
            List<IndicatorDefinition> indicators = new ArrayList<>(base.indicators());
            // Add an indicator with a bad source ref
            indicators.add(new IndicatorDefinition("bad_src_ind", "SMA", Map.of("period", 14), badSource));
            return withIndicatorsAndSelfContainedRules(base, indicators);
        });
    }

    private Arbitrary<String> badSourceNames() {
        return Arbitraries.strings().alpha().ofMinLength(3).ofMaxLength(10)
                .filter(s -> !List.of("OPEN", "HIGH", "LOW", "CLOSE", "VOLUME").contains(s))
                .map(s -> "nonexistent_" + s);
    }

    // --- Defect: Bad rule reference ---

    private Arbitrary<StrategyDefinition> badRuleRefDefinitions() {
        return badRefNames().map(badRef -> {
            StrategyDefinition base = validBase();
            List<RuleDefinition> entryRules = new ArrayList<>();
            entryRules.add(new RuleDefinition("entry1", "CROSSED_UP", Map.of("left", "CLOSE", "right", "sma1")));
            // Add a rule with a bad indicator reference
            entryRules.add(new RuleDefinition("entry_bad", "OVER", Map.of("left", badRef, "right", "CLOSE")));
            return withEntryRules(base, entryRules, "entry1 AND entry_bad");
        });
    }

    private Arbitrary<String> badRefNames() {
        return Arbitraries.strings().alpha().ofMinLength(3).ofMaxLength(10)
                .filter(s -> !List.of("OPEN", "HIGH", "LOW", "CLOSE", "VOLUME",
                        "sma1", "rsi1", "obv1").contains(s))
                .map(s -> "bad_" + s);
    }

    // --- Defect: Missing required parameter ---

    private Arbitrary<StrategyDefinition> missingParamDefinitions() {
        // SMA requires "period" — omit it
        return Arbitraries.of("SMA", "EMA", "RSI").map(type -> {
            StrategyDefinition base = validBase();
            List<IndicatorDefinition> indicators = new ArrayList<>(base.indicators());
            indicators.add(new IndicatorDefinition("missing_param_ind", type, Map.of(), "CLOSE"));
            return withIndicatorsAndSelfContainedRules(base, indicators);
        });
    }

    // --- Defect: Out-of-range parameter ---

    private Arbitrary<StrategyDefinition> outOfRangeParamDefinitions() {
        return Combinators.combine(
                Arbitraries.of("SMA", "EMA", "RSI"),
                Arbitraries.integers().between(-100, 0)
        ).as((type, badPeriod) -> {
            StrategyDefinition base = validBase();
            List<IndicatorDefinition> indicators = new ArrayList<>(base.indicators());
            indicators.add(new IndicatorDefinition("bad_range_ind", type, Map.of("period", badPeriod), "CLOSE"));
            return withIndicatorsAndSelfContainedRules(base, indicators);
        });
    }

    // --- Defect: Invalid orderConfig enums ---

    private Arbitrary<StrategyDefinition> invalidOrderTypeDefinitions() {
        return invalidEnumValues().map(badVal -> {
            StrategyDefinition base = validBase();
            return withOrderConfig(base, new OrderConfig(10, badVal, "INTRADAY", "NSE_EQ"));
        });
    }

    private Arbitrary<StrategyDefinition> invalidProductTypeDefinitions() {
        return invalidEnumValues().map(badVal -> {
            StrategyDefinition base = validBase();
            return withOrderConfig(base, new OrderConfig(10, "MARKET", badVal, "NSE_EQ"));
        });
    }

    private Arbitrary<StrategyDefinition> invalidExchangeSegmentDefinitions() {
        return invalidEnumValues().map(badVal -> {
            StrategyDefinition base = validBase();
            return withOrderConfig(base, new OrderConfig(10, "MARKET", "INTRADAY", badVal));
        });
    }

    private Arbitrary<String> invalidEnumValues() {
        return Arbitraries.strings().alpha().ofMinLength(3).ofMaxLength(12)
                .filter(s -> !List.of(
                        "LIMIT", "MARKET", "STOP_LOSS", "STOP_LOSS_MARKET",
                        "CNC", "INTRADAY", "MARGIN", "MTF", "CO", "BO",
                        "NSE_EQ", "NSE_FNO", "BSE_EQ", "BSE_FNO", "MCX_COMM"
                ).contains(s))
                .map(s -> "INVALID_" + s);
    }

    // --- Valid base definition ---

    private StrategyDefinition validBase() {
        return new StrategyDefinition(
                "test-strategy-v1",
                "Test Strategy",
                "A valid base strategy",
                "5m",
                List.of(
                        new IndicatorDefinition("sma1", "SMA", Map.of("period", 14), "CLOSE"),
                        new IndicatorDefinition("rsi1", "RSI", Map.of("period", 14), "CLOSE")
                ),
                List.of(
                        new RuleDefinition("entry1", "CROSSED_UP", Map.of("left", "CLOSE", "right", "sma1"))
                ),
                "entry1",
                List.of(
                        new RuleDefinition("exit1", "CROSSED_DOWN", Map.of("left", "CLOSE", "right", "sma1"))
                ),
                "exit1",
                new OrderConfig(10, "MARKET", "INTRADAY", "NSE_EQ"),
                new RiskManagement(2.0, 1.5, "15:15"),
                List.of("11536"),
                LocalDateTime.now(),
                LocalDateTime.now()
        );
    }

    // --- Helper: replace indicators with self-contained rules (no indicator refs in rules) ---

    private StrategyDefinition withIndicatorsAndSelfContainedRules(
            StrategyDefinition base, List<IndicatorDefinition> indicators) {
        return new StrategyDefinition(
                base.strategyId(), base.strategyName(), base.description(), base.barPeriod(),
                indicators,
                List.of(new RuleDefinition("entry1", "CROSSED_UP", Map.of("left", "CLOSE", "right", "HIGH"))),
                "entry1",
                List.of(new RuleDefinition("exit1", "CROSSED_DOWN", Map.of("left", "CLOSE", "right", "LOW"))),
                "exit1",
                base.orderConfig(), base.riskManagement(), base.universe(),
                base.createdAt(), base.updatedAt()
        );
    }

    // --- Helper: replace entry rules ---

    private StrategyDefinition withEntryRules(
            StrategyDefinition base, List<RuleDefinition> entryRules, String entryComposition) {
        return new StrategyDefinition(
                base.strategyId(), base.strategyName(), base.description(), base.barPeriod(),
                base.indicators(), entryRules, entryComposition,
                base.exitRules(), base.exitComposition(),
                base.orderConfig(), base.riskManagement(), base.universe(),
                base.createdAt(), base.updatedAt()
        );
    }

    // --- Helper: replace orderConfig ---

    private StrategyDefinition withOrderConfig(StrategyDefinition base, OrderConfig orderConfig) {
        return new StrategyDefinition(
                base.strategyId(), base.strategyName(), base.description(), base.barPeriod(),
                base.indicators(), base.entryRules(), base.entryComposition(),
                base.exitRules(), base.exitComposition(),
                orderConfig, base.riskManagement(), base.universe(),
                base.createdAt(), base.updatedAt()
        );
    }
}
