package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;
import org.ta4j.core.Rule;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;
import org.ta4j.core.indicators.helpers.ConstantIndicator;
import org.ta4j.core.rules.OverIndicatorRule;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 6: Rule Composition Parsing
 *
 * For any valid composition expression string built from defined rule IDs combined
 * with AND, OR, NOT, and parentheses, parsing the expression SHALL produce a valid
 * ta4j Rule object. For any expression referencing an undefined rule ID, parsing
 * SHALL fail with an error.
 *
 * **Validates: Requirements 2.4, 4.4**
 */
class RuleCompositionParsingTest {

    private final CompositionExpressionParser parser;
    private final BarSeries series;

    // Fixed set of rule IDs used for expression generation
    private static final List<String> RULE_IDS = List.of("r1", "r2", "r3", "r4", "r5");

    RuleCompositionParsingTest() {
        this.parser = new CompositionExpressionParser();
        this.series = createTestBarSeries();
    }

    /**
     * **Validates: Requirements 2.4, 4.4**
     *
     * For any valid composition expression built from defined rule IDs with
     * AND/OR/NOT/parens, parsing produces a non-null ta4j Rule without throwing.
     */
    @Property(tries = 100)
    void validExpressionsProduceValidRules(
            @ForAll("compositionExpressions") String expression) {

        Map<String, Rule> ruleMap = buildRuleMap(RULE_IDS);

        Rule result = parser.parse(expression, ruleMap);

        assertThat(result)
                .as("Valid expression '%s' should produce a non-null Rule", expression)
                .isNotNull();
    }

    /**
     * **Validates: Requirements 2.4, 4.4**
     *
     * For any expression referencing at least one undefined rule ID,
     * parsing fails with CompositionParseException containing the undefined ID.
     */
    @Property(tries = 100)
    void expressionsWithUndefinedRuleIdsFail(
            @ForAll("expressionsWithUndefinedIds") ExpressionWithUndefined testCase) {

        Map<String, Rule> ruleMap = buildRuleMap(RULE_IDS);

        assertThatThrownBy(() -> parser.parse(testCase.expression(), ruleMap))
                .isInstanceOf(CompositionParseException.class)
                .hasMessageContaining(testCase.undefinedId());
    }

    // --- Arbitrary providers ---

    /**
     * Generates valid composition expressions from the fixed RULE_IDS set.
     * Recursively builds expressions with AND/OR/NOT/parens up to depth 3.
     */
    @Provide
    Arbitrary<String> compositionExpressions() {
        return compositionExpressionAtDepth(0);
    }

    private Arbitrary<String> compositionExpressionAtDepth(int depth) {
        // Base case: just a rule ID
        Arbitrary<String> ruleIdArb = Arbitraries.of(RULE_IDS);

        if (depth >= 3) {
            return ruleIdArb;
        }

        // Recursive cases
        Arbitrary<String> notExpr = compositionExpressionAtDepth(depth + 1)
                .map(inner -> "NOT " + inner);

        Arbitrary<String> andExpr = compositionExpressionAtDepth(depth + 1)
                .flatMap(left -> compositionExpressionAtDepth(depth + 1)
                        .map(right -> left + " AND " + right));

        Arbitrary<String> orExpr = compositionExpressionAtDepth(depth + 1)
                .flatMap(left -> compositionExpressionAtDepth(depth + 1)
                        .map(right -> left + " OR " + right));

        Arbitrary<String> parenExpr = compositionExpressionAtDepth(depth + 1)
                .map(inner -> "(" + inner + ")");

        return Arbitraries.oneOf(ruleIdArb, notExpr, andExpr, orExpr, parenExpr);
    }

    /**
     * Generates expressions that contain at least one undefined rule ID.
     * Takes a valid expression and replaces one rule ID with an undefined one.
     */
    @Provide
    Arbitrary<ExpressionWithUndefined> expressionsWithUndefinedIds() {
        Arbitrary<String> undefinedIdArb = Arbitraries.of(
                "undefined_x", "no_such_rule", "missing_rule", "bad_ref");

        // Generate a simple expression structure with the undefined ID injected
        return undefinedIdArb.flatMap(undefinedId ->
                Arbitraries.of(
                        // Single undefined ID
                        new ExpressionWithUndefined(undefinedId, undefinedId),
                        // Undefined in AND expression
                        new ExpressionWithUndefined("r1 AND " + undefinedId, undefinedId),
                        // Undefined in OR expression
                        new ExpressionWithUndefined(undefinedId + " OR r2", undefinedId),
                        // Undefined in NOT expression
                        new ExpressionWithUndefined("NOT " + undefinedId, undefinedId),
                        // Undefined in parenthesized expression
                        new ExpressionWithUndefined("r1 AND (" + undefinedId + " OR r3)", undefinedId),
                        // Undefined in complex expression
                        new ExpressionWithUndefined("(r1 OR r2) AND NOT " + undefinedId, undefinedId)
                )
        );
    }

    // --- Helpers ---

    private Map<String, Rule> buildRuleMap(List<String> ruleIds) {
        ClosePriceIndicator close = new ClosePriceIndicator(series);
        Map<String, Rule> ruleMap = new HashMap<>();
        for (int i = 0; i < ruleIds.size(); i++) {
            ConstantIndicator<org.ta4j.core.num.Num> constant =
                    new ConstantIndicator<>(series, series.numFactory().numOf(10 + i * 10));
            ruleMap.put(ruleIds.get(i), new OverIndicatorRule(close, constant));
        }
        return ruleMap;
    }

    private BarSeries createTestBarSeries() {
        BarSeries result = new BaseBarSeriesBuilder().withName("composition-test").build();
        Instant time = Instant.now().minus(Duration.ofDays(30));
        Random random = new Random(42);
        for (int i = 0; i < 30; i++) {
            double close = 100 + random.nextDouble() * 50;
            double open = close + (random.nextDouble() - 0.5) * 5;
            double high = Math.max(open, close) + random.nextDouble() * 3;
            double low = Math.min(open, close) - random.nextDouble() * 3;
            result.barBuilder()
                    .timePeriod(Duration.ofMinutes(5))
                    .endTime(time.plus(Duration.ofMinutes(5L * (i + 1))))
                    .openPrice(open)
                    .highPrice(high)
                    .lowPrice(low)
                    .closePrice(close)
                    .volume(1000 + random.nextDouble() * 5000)
                    .add();
        }
        return result;
    }

    /**
     * Test data record pairing an expression with the undefined ID it contains.
     */
    record ExpressionWithUndefined(String expression, String undefinedId) {}
}
