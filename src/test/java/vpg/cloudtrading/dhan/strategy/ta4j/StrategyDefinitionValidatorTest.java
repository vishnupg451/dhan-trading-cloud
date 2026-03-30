package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Comprehensive unit tests for StrategyDefinitionValidator.
 *
 * Validates: Requirements 2.1, 2.2, 2.5, 9.1, 9.2, 9.3, 9.4, 9.5, 9.7
 */
class StrategyDefinitionValidatorTest {

    private StrategyDefinitionValidator validator;
    private IndicatorRegistry indicatorRegistry;
    private RuleRegistry ruleRegistry;

    @BeforeEach
    void setUp() {
        indicatorRegistry = new IndicatorRegistry();
        ruleRegistry = new RuleRegistry();

        // Register indicators via config
        IndicatorRegistrationConfig indicatorConfig = new IndicatorRegistrationConfig(indicatorRegistry, null);
        indicatorConfig.registerAllIndicators();

        // Register rules via config
        RuleRegistrationConfig ruleConfig = new RuleRegistrationConfig(ruleRegistry);
        ruleConfig.registerAllRules();

        validator = new StrategyDefinitionValidator(indicatorRegistry, ruleRegistry);
    }

    // --- Helper to build a valid StrategyDefinition ---

    private StrategyDefinition validDefinition() {
        return new StrategyDefinition(
            "test-strategy-1",
            "Test Strategy",
            "A test strategy",
            "5m",
            List.of(
                new IndicatorDefinition("sma", "SMA", Map.of("period", 14), "CLOSE"),
                new IndicatorDefinition("rsi", "RSI", Map.of("period", 14), "CLOSE")
            ),
            List.of(
                new RuleDefinition("entry1", "CROSSED_UP", Map.of("left", "CLOSE", "right", "sma"))
            ),
            "entry1",
            List.of(
                new RuleDefinition("exit1", "CROSSED_DOWN", Map.of("left", "CLOSE", "right", "sma"))
            ),
            "exit1",
            new OrderConfig(10, "MARKET", "INTRADAY", "NSE_EQ"),
            new RiskManagement(2.0, 1.5, "15:15"),
            List.of("11536"),
            LocalDateTime.now(),
            LocalDateTime.now()
        );
    }

    // ========== Valid definition ==========

    @Test
    void validDefinitionReturnsValid() {
        ValidationResult result = validator.validate(validDefinition());
        assertThat(result.valid()).isTrue();
        assertThat(result.errors()).isEmpty();
    }

    @Test
    void nullDefinitionReturnsError() {
        ValidationResult result = validator.validate(null);
        assertThat(result.valid()).isFalse();
        assertThat(result.errors()).hasSize(1);
        assertThat(result.errors().get(0).field()).isEqualTo("strategyDefinition");
    }

    // ========== Required field validation ==========

    @Nested
    class RequiredFieldValidation {

        @Test
        void missingStrategyIdReportsError() {
            StrategyDefinition def = withStrategyId(null);
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e -> e.field().equals("strategyId"));
        }

        @Test
        void blankStrategyNameReportsError() {
            StrategyDefinition def = withStrategyName("  ");
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e -> e.field().equals("strategyName"));
        }

        @Test
        void nullIndicatorsReportsError() {
            StrategyDefinition def = withIndicators(null);
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e -> e.field().equals("indicators"));
        }

        @Test
        void emptyEntryRulesReportsError() {
            StrategyDefinition def = withEntryRules(List.of());
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e -> e.field().equals("entryRules"));
        }

        @Test
        void nullEntryCompositionReportsError() {
            StrategyDefinition def = withEntryComposition(null);
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e -> e.field().equals("entryComposition"));
        }

        @Test
        void nullExitRulesReportsError() {
            StrategyDefinition def = withExitRules(null);
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e -> e.field().equals("exitRules"));
        }

        @Test
        void nullOrderConfigReportsError() {
            StrategyDefinition def = withOrderConfig(null);
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e -> e.field().equals("orderConfig"));
        }

        @Test
        void nullRiskManagementReportsError() {
            StrategyDefinition def = withRiskManagement(null);
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e -> e.field().equals("riskManagement"));
        }

        @Test
        void emptyUniverseReportsError() {
            StrategyDefinition def = withUniverse(List.of());
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e -> e.field().equals("universe"));
        }

        @Test
        void multipleFieldsMissingReportsAllErrors() {
            StrategyDefinition def = new StrategyDefinition(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null
            );
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors().size()).isGreaterThanOrEqualTo(9);
        }
    }

    // ========== Indicator type validation ==========

    @Nested
    class IndicatorTypeValidation {

        @Test
        void unknownIndicatorTypeReportsError() {
            StrategyDefinition def = withIndicators(List.of(
                new IndicatorDefinition("ind1", "NONEXISTENT_INDICATOR", Map.of(), "CLOSE")
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e ->
                e.field().equals("indicators[0].type") && e.message().contains("NONEXISTENT_INDICATOR"));
        }

        @Test
        void validIndicatorTypePassesValidation() {
            ValidationResult result = validator.validate(validDefinition());
            assertThat(result.valid()).isTrue();
        }

        @Test
        void blankIndicatorTypeReportsError() {
            StrategyDefinition def = withIndicators(List.of(
                new IndicatorDefinition("ind1", "", Map.of(), "CLOSE")
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e -> e.field().equals("indicators[0].type"));
        }
    }

    // ========== Indicator source validation ==========

    @Nested
    class IndicatorSourceValidation {

        @Test
        void builtInSourcesAreValid() {
            for (String source : List.of("OPEN", "HIGH", "LOW", "CLOSE", "VOLUME")) {
                StrategyDefinition def = withIndicators(List.of(
                    new IndicatorDefinition("ind1", "SMA", Map.of("period", 14), source)
                ));
                ValidationResult result = validator.validate(def);
                assertThat(result.valid()).as("Source %s should be valid", source).isTrue();
            }
        }

        @Test
        void indicatorReferencingAnotherIndicatorIdIsValid() {
            StrategyDefinition def = withIndicators(List.of(
                new IndicatorDefinition("obv", "OBV", Map.of(), null),
                new IndicatorDefinition("obv_sma", "SMA", Map.of("period", 20), "obv")
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isTrue();
        }

        @Test
        void invalidSourceReferenceReportsError() {
            StrategyDefinition def = withIndicators(List.of(
                new IndicatorDefinition("ind1", "SMA", Map.of("period", 14), "NONEXISTENT_SOURCE")
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e ->
                e.field().equals("indicators[0].source") && e.message().contains("NONEXISTENT_SOURCE"));
        }

        @Test
        void nullSourceIsValid() {
            StrategyDefinition def = withIndicators(List.of(
                new IndicatorDefinition("ind1", "OBV", Map.of(), null)
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isTrue();
        }
    }

    // ========== Circular dependency detection ==========

    @Nested
    class CircularDependencyDetection {

        @Test
        void directCycleIsDetected() {
            StrategyDefinition def = withIndicators(List.of(
                new IndicatorDefinition("a", "SMA", Map.of("period", 14), "b"),
                new IndicatorDefinition("b", "SMA", Map.of("period", 14), "a")
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e ->
                e.field().equals("indicators") && e.message().contains("Cycle detected"));
        }

        @Test
        void transitiveCycleIsDetected() {
            StrategyDefinition def = withIndicators(List.of(
                new IndicatorDefinition("a", "SMA", Map.of("period", 14), "b"),
                new IndicatorDefinition("b", "EMA", Map.of("period", 14), "c"),
                new IndicatorDefinition("c", "SMA", Map.of("period", 14), "a")
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e ->
                e.field().equals("indicators") && e.message().contains("Cycle detected"));
        }

        @Test
        void acyclicChainIsValid() {
            StrategyDefinition def = withIndicators(List.of(
                new IndicatorDefinition("obv", "OBV", Map.of(), null),
                new IndicatorDefinition("obv_sma", "SMA", Map.of("period", 20), "obv"),
                new IndicatorDefinition("obv_sma_ema", "EMA", Map.of("period", 10), "obv_sma")
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isTrue();
        }

        @Test
        void cyclePathIncludesAllNodesInCycle() {
            StrategyDefinition def = withIndicators(List.of(
                new IndicatorDefinition("a", "SMA", Map.of("period", 14), "b"),
                new IndicatorDefinition("b", "SMA", Map.of("period", 14), "a")
            ));
            ValidationResult result = validator.validate(def);
            ValidationError cycleError = result.errors().stream()
                .filter(e -> e.message().contains("Cycle detected"))
                .findFirst().orElseThrow();
            assertThat(cycleError.message()).contains("a");
            assertThat(cycleError.message()).contains("b");
        }
    }

    // ========== Rule validation ==========

    @Nested
    class RuleValidation {

        @Test
        void unknownRuleTypeReportsError() {
            StrategyDefinition def = withEntryRules(List.of(
                new RuleDefinition("r1", "NONEXISTENT_RULE", Map.of())
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e ->
                e.field().equals("entryRules[0].type") && e.message().contains("NONEXISTENT_RULE"));
        }

        @Test
        void ruleReferencingValidIndicatorIdPasses() {
            ValidationResult result = validator.validate(validDefinition());
            assertThat(result.valid()).isTrue();
        }

        @Test
        void ruleReferencingInvalidIndicatorIdReportsError() {
            StrategyDefinition def = withEntryRules(List.of(
                new RuleDefinition("r1", "CROSSED_UP", Map.of("left", "CLOSE", "right", "nonexistent_ind"))
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e ->
                e.field().equals("entryRules[0].params.right")
                    && e.message().contains("nonexistent_ind"));
        }

        @Test
        void ruleReferencingBuiltInSourcePasses() {
            StrategyDefinition def = withEntryRules(List.of(
                new RuleDefinition("r1", "CROSSED_UP", Map.of("left", "CLOSE", "right", "HIGH"))
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isTrue();
        }

        @Test
        void ruleWithNumericConstantParamPasses() {
            StrategyDefinition def = withEntryRules(List.of(
                new RuleDefinition("r1", "UNDER", Map.of("left", "rsi", "right", 30))
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isTrue();
        }

        @Test
        void exitRuleWithInvalidRefReportsError() {
            StrategyDefinition def = withExitRules(List.of(
                new RuleDefinition("r1", "OVER", Map.of("left", "bad_ref", "right", "CLOSE"))
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e ->
                e.field().equals("exitRules[0].params.left") && e.message().contains("bad_ref"));
        }

        @Test
        void blankRuleIdReportsError() {
            StrategyDefinition def = withEntryRules(List.of(
                new RuleDefinition("", "CROSSED_UP", Map.of("left", "CLOSE", "right", "sma"))
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e -> e.field().equals("entryRules[0].id"));
        }
    }

    // ========== Indicator parameter validation ==========

    @Nested
    class IndicatorParameterValidation {

        @Test
        void missingRequiredPeriodParamReportsError() {
            StrategyDefinition def = withIndicators(List.of(
                new IndicatorDefinition("ind1", "SMA", Map.of(), "CLOSE")
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e ->
                e.field().equals("indicators[0].params.period")
                    && e.message().contains("period"));
        }

        @Test
        void zeroPeriodParamReportsError() {
            StrategyDefinition def = withIndicators(List.of(
                new IndicatorDefinition("ind1", "SMA", Map.of("period", 0), "CLOSE")
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e ->
                e.field().equals("indicators[0].params.period")
                    && e.message().contains("must be > 0"));
        }

        @Test
        void negativePeriodParamReportsError() {
            StrategyDefinition def = withIndicators(List.of(
                new IndicatorDefinition("ind1", "RSI", Map.of("period", -5), "CLOSE")
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e ->
                e.field().contains("period") && e.message().contains("must be > 0"));
        }

        @Test
        void validPeriodParamPasses() {
            StrategyDefinition def = withIndicators(List.of(
                new IndicatorDefinition("ind1", "SMA", Map.of("period", 14), "CLOSE")
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isTrue();
        }

        @Test
        void indicatorWithNoRequiredParamsPasses() {
            StrategyDefinition def = withIndicators(List.of(
                new IndicatorDefinition("ind1", "OBV", Map.of(), null)
            ));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isTrue();
        }
    }

    // ========== OrderConfig enum validation ==========

    @Nested
    class OrderConfigValidation {

        @Test
        void validOrderConfigPasses() {
            ValidationResult result = validator.validate(validDefinition());
            assertThat(result.valid()).isTrue();
        }

        @Test
        void invalidOrderTypeReportsError() {
            StrategyDefinition def = withOrderConfig(new OrderConfig(10, "INVALID_TYPE", "INTRADAY", "NSE_EQ"));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e ->
                e.field().equals("orderConfig.orderType") && e.message().contains("INVALID_TYPE"));
        }

        @Test
        void invalidProductTypeReportsError() {
            StrategyDefinition def = withOrderConfig(new OrderConfig(10, "MARKET", "BAD_PRODUCT", "NSE_EQ"));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e ->
                e.field().equals("orderConfig.productType") && e.message().contains("BAD_PRODUCT"));
        }

        @Test
        void invalidExchangeSegmentReportsError() {
            StrategyDefinition def = withOrderConfig(new OrderConfig(10, "MARKET", "INTRADAY", "INVALID_SEG"));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e ->
                e.field().equals("orderConfig.exchangeSegment") && e.message().contains("INVALID_SEG"));
        }

        @Test
        void zeroQuantityReportsError() {
            StrategyDefinition def = withOrderConfig(new OrderConfig(0, "MARKET", "INTRADAY", "NSE_EQ"));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors()).anyMatch(e ->
                e.field().equals("orderConfig.quantity") && e.message().contains("must be > 0"));
        }

        @Test
        void allValidEnumValuesPasses() {
            for (String ot : List.of("LIMIT", "MARKET", "STOP_LOSS", "STOP_LOSS_MARKET")) {
                StrategyDefinition def = withOrderConfig(new OrderConfig(10, ot, "INTRADAY", "NSE_EQ"));
                assertThat(validator.validate(def).valid()).as("OrderType %s should be valid", ot).isTrue();
            }
        }

        @Test
        void multipleInvalidEnumFieldsReportsAllErrors() {
            StrategyDefinition def = withOrderConfig(new OrderConfig(0, "BAD", "BAD", "BAD"));
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            assertThat(result.errors().size()).isGreaterThanOrEqualTo(4);
        }
    }

    // ========== Error collection (doesn't fail fast) ==========

    @Nested
    class ErrorCollection {

        @Test
        void collectsAllErrorsNotJustFirst() {
            StrategyDefinition def = new StrategyDefinition(
                null, null, null, null,
                List.of(new IndicatorDefinition("ind1", "NONEXISTENT", Map.of(), "BAD_SOURCE")),
                List.of(new RuleDefinition("r1", "BAD_RULE", Map.of("left", "bad_ref"))),
                "r1",
                List.of(new RuleDefinition("r2", "BAD_RULE2", Map.of())),
                "r2",
                new OrderConfig(0, "BAD", "BAD", "BAD"),
                null,
                null,
                null, null
            );
            ValidationResult result = validator.validate(def);
            assertThat(result.valid()).isFalse();
            // Should have errors for: strategyId, strategyName, indicator type, source,
            // entry rule type, exit rule type, orderConfig (4 fields), riskManagement, universe
            assertThat(result.errors().size()).isGreaterThanOrEqualTo(8);
        }
    }

    // ========== Helper methods for creating modified definitions ==========

    private StrategyDefinition withStrategyId(String strategyId) {
        StrategyDefinition v = validDefinition();
        return new StrategyDefinition(strategyId, v.strategyName(), v.description(), v.barPeriod(),
            v.indicators(), v.entryRules(), v.entryComposition(), v.exitRules(), v.exitComposition(),
            v.orderConfig(), v.riskManagement(), v.universe(), v.createdAt(), v.updatedAt());
    }

    private StrategyDefinition withStrategyName(String strategyName) {
        StrategyDefinition v = validDefinition();
        return new StrategyDefinition(v.strategyId(), strategyName, v.description(), v.barPeriod(),
            v.indicators(), v.entryRules(), v.entryComposition(), v.exitRules(), v.exitComposition(),
            v.orderConfig(), v.riskManagement(), v.universe(), v.createdAt(), v.updatedAt());
    }

    private StrategyDefinition withIndicators(List<IndicatorDefinition> indicators) {
        StrategyDefinition v = validDefinition();
        // Use rules that only reference built-in sources so they don't depend on specific indicator IDs
        List<RuleDefinition> entryRules = List.of(
            new RuleDefinition("entry1", "CROSSED_UP", Map.of("left", "CLOSE", "right", "HIGH"))
        );
        List<RuleDefinition> exitRules = List.of(
            new RuleDefinition("exit1", "CROSSED_DOWN", Map.of("left", "CLOSE", "right", "LOW"))
        );
        return new StrategyDefinition(v.strategyId(), v.strategyName(), v.description(), v.barPeriod(),
            indicators, entryRules, "entry1", exitRules, "exit1",
            v.orderConfig(), v.riskManagement(), v.universe(), v.createdAt(), v.updatedAt());
    }

    private StrategyDefinition withEntryRules(List<RuleDefinition> entryRules) {
        StrategyDefinition v = validDefinition();
        return new StrategyDefinition(v.strategyId(), v.strategyName(), v.description(), v.barPeriod(),
            v.indicators(), entryRules, v.entryComposition(), v.exitRules(), v.exitComposition(),
            v.orderConfig(), v.riskManagement(), v.universe(), v.createdAt(), v.updatedAt());
    }

    private StrategyDefinition withEntryComposition(String entryComposition) {
        StrategyDefinition v = validDefinition();
        return new StrategyDefinition(v.strategyId(), v.strategyName(), v.description(), v.barPeriod(),
            v.indicators(), v.entryRules(), entryComposition, v.exitRules(), v.exitComposition(),
            v.orderConfig(), v.riskManagement(), v.universe(), v.createdAt(), v.updatedAt());
    }

    private StrategyDefinition withExitRules(List<RuleDefinition> exitRules) {
        StrategyDefinition v = validDefinition();
        return new StrategyDefinition(v.strategyId(), v.strategyName(), v.description(), v.barPeriod(),
            v.indicators(), v.entryRules(), v.entryComposition(), exitRules, v.exitComposition(),
            v.orderConfig(), v.riskManagement(), v.universe(), v.createdAt(), v.updatedAt());
    }

    private StrategyDefinition withOrderConfig(OrderConfig orderConfig) {
        StrategyDefinition v = validDefinition();
        return new StrategyDefinition(v.strategyId(), v.strategyName(), v.description(), v.barPeriod(),
            v.indicators(), v.entryRules(), v.entryComposition(), v.exitRules(), v.exitComposition(),
            orderConfig, v.riskManagement(), v.universe(), v.createdAt(), v.updatedAt());
    }

    private StrategyDefinition withRiskManagement(RiskManagement riskManagement) {
        StrategyDefinition v = validDefinition();
        return new StrategyDefinition(v.strategyId(), v.strategyName(), v.description(), v.barPeriod(),
            v.indicators(), v.entryRules(), v.entryComposition(), v.exitRules(), v.exitComposition(),
            v.orderConfig(), riskManagement, v.universe(), v.createdAt(), v.updatedAt());
    }

    private StrategyDefinition withUniverse(List<String> universe) {
        StrategyDefinition v = validDefinition();
        return new StrategyDefinition(v.strategyId(), v.strategyName(), v.description(), v.barPeriod(),
            v.indicators(), v.entryRules(), v.entryComposition(), v.exitRules(), v.exitComposition(),
            v.orderConfig(), v.riskManagement(), universe, v.createdAt(), v.updatedAt());
    }
}
