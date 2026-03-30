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
 * Property 5: Circular Indicator Dependency Detection
 *
 * For any set of IndicatorDefinition objects containing a circular dependency
 * (A → B → ... → A), validation SHALL reject the definition with an error
 * message identifying the cycle.
 *
 * Validates: Requirements 2.5
 */
class CircularDependencyDetectionTest {

    private final StrategyDefinitionValidator validator;

    CircularDependencyDetectionTest() {
        IndicatorRegistry indicatorRegistry = new IndicatorRegistry();
        RuleRegistry ruleRegistry = new RuleRegistry();
        new IndicatorRegistrationConfig(indicatorRegistry, null).registerAllIndicators();
        new RuleRegistrationConfig(ruleRegistry).registerAllRules();
        this.validator = new StrategyDefinitionValidator(indicatorRegistry, ruleRegistry);
    }

    /**
     * **Validates: Requirements 2.5**
     *
     * For any indicator set containing a cycle, the validator must reject
     * the definition with an error containing "Cycle detected".
     */
    @Property(tries = 100)
    void cyclicIndicatorSetsCauseValidationFailureWithCycleMessage(
            @ForAll("cyclicIndicatorSets") List<IndicatorDefinition> cyclicIndicators) {

        StrategyDefinition definition = wrapInValidDefinition(cyclicIndicators);
        ValidationResult result = validator.validate(definition);

        assertThat(result.valid())
                .as("Definition with cyclic indicators should be invalid")
                .isFalse();

        assertThat(result.errors())
                .as("Errors should contain a 'Cycle detected' message on the 'indicators' field")
                .anyMatch(e -> "indicators".equals(e.field()) && e.message().contains("Cycle detected"));
    }


    // --- Arbitrary providers ---

    /**
     * Generates indicator lists that always contain at least one cycle.
     *
     * Strategy: pick a random cycle length (2..5), generate a chain of indicators
     * where the last one points back to the first, forming a cycle. All indicators
     * use valid registered types (SMA/EMA) with valid params so the only validation
     * error is the circular dependency.
     */
    @Provide
    Arbitrary<List<IndicatorDefinition>> cyclicIndicatorSets() {
        // Cycle length between 2 (direct A→B→A) and 5 (transitive chain)
        return Arbitraries.integers().between(2, 5).flatMap(cycleLen -> {
            // Pick indicator types for each node in the cycle
            Arbitrary<List<String>> typesArb = Arbitraries.of("SMA", "EMA")
                    .list().ofSize(cycleLen);
            // Pick periods for each node
            Arbitrary<List<Integer>> periodsArb = Arbitraries.integers().between(5, 50)
                    .list().ofSize(cycleLen);

            return Combinators.combine(typesArb, periodsArb).as((types, periods) -> {
                List<IndicatorDefinition> indicators = new ArrayList<>();
                // Generate IDs: ind_0, ind_1, ..., ind_{cycleLen-1}
                for (int i = 0; i < cycleLen; i++) {
                    String id = "ind_" + i;
                    String type = types.get(i);
                    int period = periods.get(i);
                    // Each indicator sources from the next one; last sources from first (cycle)
                    String source = "ind_" + ((i + 1) % cycleLen);
                    indicators.add(new IndicatorDefinition(id, type, Map.of("period", period), source));
                }
                return indicators;
            });
        });
    }

    // --- Helper to wrap cyclic indicators in a full valid StrategyDefinition ---

    private StrategyDefinition wrapInValidDefinition(List<IndicatorDefinition> indicators) {
        // Rules reference only built-in sources so they don't depend on indicator IDs
        List<RuleDefinition> entryRules = List.of(
                new RuleDefinition("entry1", "CROSSED_UP", Map.of("left", "CLOSE", "right", "HIGH")));
        List<RuleDefinition> exitRules = List.of(
                new RuleDefinition("exit1", "CROSSED_DOWN", Map.of("left", "CLOSE", "right", "LOW")));

        return new StrategyDefinition(
                "cycle-test-strategy",
                "Cycle Test Strategy",
                "Tests circular dependency detection",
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
