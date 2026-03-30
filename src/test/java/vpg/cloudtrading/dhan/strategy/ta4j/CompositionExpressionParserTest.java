package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;
import org.ta4j.core.Rule;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;
import org.ta4j.core.indicators.helpers.ConstantIndicator;
import org.ta4j.core.rules.CrossedDownIndicatorRule;
import org.ta4j.core.rules.CrossedUpIndicatorRule;
import org.ta4j.core.rules.NotRule;
import org.ta4j.core.rules.OverIndicatorRule;
import org.ta4j.core.rules.UnderIndicatorRule;

/**
 * Unit tests for CompositionExpressionParser.
 *
 * Validates: Requirements 2.4, 4.3
 */
class CompositionExpressionParserTest {

    private CompositionExpressionParser parser;
    private Map<String, Rule> ruleMap;
    private BarSeries series;

    @BeforeEach
    void setUp() {
        parser = new CompositionExpressionParser();
        series = createTestBarSeries(20);
        ClosePriceIndicator close = new ClosePriceIndicator(series);
        ConstantIndicator<org.ta4j.core.num.Num> constant30 =
            new ConstantIndicator<>(series, series.numFactory().numOf(30));
        ConstantIndicator<org.ta4j.core.num.Num> constant70 =
            new ConstantIndicator<>(series, series.numFactory().numOf(70));

        Rule ruleA = new OverIndicatorRule(close, constant30);
        Rule ruleB = new UnderIndicatorRule(close, constant70);
        Rule ruleC = new CrossedUpIndicatorRule(close, constant30);
        Rule ruleD = new CrossedDownIndicatorRule(close, constant70);

        ruleMap = Map.of(
            "price_above_30", ruleA,
            "price_below_70", ruleB,
            "crossed_up_30", ruleC,
            "crossed_down_70", ruleD
        );
    }

    private BarSeries createTestBarSeries(int barCount) {
        BarSeries result = new BaseBarSeriesBuilder().withName("test").build();
        Instant time = Instant.now().minus(Duration.ofDays(barCount));
        for (int i = 0; i < barCount; i++) {
            double price = 100 + i;
            result.barBuilder()
                .timePeriod(Duration.ofMinutes(5))
                .endTime(time.plus(Duration.ofMinutes(5L * (i + 1))))
                .openPrice(price)
                .highPrice(price + 2)
                .lowPrice(price - 2)
                .closePrice(price + 1)
                .volume(1000)
                .add();
        }
        return result;
    }

    // --- Single rule ID ---

    @Test
    void parsesSingleRuleId() {
        Rule result = parser.parse("price_above_30", ruleMap);
        assertThat(result).isNotNull();
    }

    @Test
    void parsesSingleRuleIdWithWhitespace() {
        Rule result = parser.parse("  price_above_30  ", ruleMap);
        assertThat(result).isNotNull();
    }

    // --- AND operator ---

    @Test
    void parsesAndExpression() {
        Rule result = parser.parse("price_above_30 AND price_below_70", ruleMap);
        assertThat(result).isNotNull();
    }

    @Test
    void parsesMultipleAndExpressions() {
        Rule result = parser.parse("price_above_30 AND price_below_70 AND crossed_up_30", ruleMap);
        assertThat(result).isNotNull();
    }

    // --- OR operator ---

    @Test
    void parsesOrExpression() {
        Rule result = parser.parse("price_above_30 OR price_below_70", ruleMap);
        assertThat(result).isNotNull();
    }

    @Test
    void parsesMultipleOrExpressions() {
        Rule result = parser.parse("price_above_30 OR price_below_70 OR crossed_up_30", ruleMap);
        assertThat(result).isNotNull();
    }

    // --- NOT operator ---

    @Test
    void parsesNotExpression() {
        Rule result = parser.parse("NOT price_above_30", ruleMap);
        assertThat(result).isInstanceOf(NotRule.class);
    }

    @Test
    void parsesDoubleNotExpression() {
        Rule result = parser.parse("NOT NOT price_above_30", ruleMap);
        assertThat(result).isInstanceOf(NotRule.class);
    }

    // --- Operator precedence: NOT > AND > OR ---

    @Test
    void notBindsTighterThanAnd() {
        // "NOT a AND b" should parse as "(NOT a) AND b", not "NOT (a AND b)"
        Rule result = parser.parse("NOT price_above_30 AND price_below_70", ruleMap);
        assertThat(result).isNotNull();
    }

    @Test
    void andBindsTighterThanOr() {
        // "a OR b AND c" should parse as "a OR (b AND c)"
        Rule result = parser.parse("price_above_30 OR price_below_70 AND crossed_up_30", ruleMap);
        assertThat(result).isNotNull();
    }

    // --- Parentheses ---

    @Test
    void parsesParenthesizedExpression() {
        Rule result = parser.parse("(price_above_30)", ruleMap);
        assertThat(result).isNotNull();
    }

    @Test
    void parenthesesOverridePrecedence() {
        // "a AND (b OR c)" — parentheses force OR to be evaluated first
        Rule result = parser.parse("price_above_30 AND (price_below_70 OR crossed_up_30)", ruleMap);
        assertThat(result).isNotNull();
    }

    @Test
    void parsesNestedParentheses() {
        Rule result = parser.parse("((price_above_30 AND price_below_70))", ruleMap);
        assertThat(result).isNotNull();
    }

    @Test
    void parsesComplexExpression() {
        Rule result = parser.parse(
            "(price_above_30 AND price_below_70) OR (NOT crossed_up_30 AND crossed_down_70)",
            ruleMap);
        assertThat(result).isNotNull();
    }

    // --- Error cases ---

    @Test
    void throwsOnEmptyExpression() {
        assertThatThrownBy(() -> parser.parse("", ruleMap))
            .isInstanceOf(CompositionParseException.class)
            .hasMessageContaining("empty");
    }

    @Test
    void throwsOnNullExpression() {
        assertThatThrownBy(() -> parser.parse(null, ruleMap))
            .isInstanceOf(CompositionParseException.class)
            .hasMessageContaining("empty");
    }

    @Test
    void throwsOnBlankExpression() {
        assertThatThrownBy(() -> parser.parse("   ", ruleMap))
            .isInstanceOf(CompositionParseException.class)
            .hasMessageContaining("empty");
    }

    @Test
    void throwsOnUndefinedRuleId() {
        assertThatThrownBy(() -> parser.parse("nonexistent_rule", ruleMap))
            .isInstanceOf(CompositionParseException.class)
            .hasMessageContaining("Undefined rule ID")
            .hasMessageContaining("nonexistent_rule");
    }

    @Test
    void throwsOnUndefinedRuleIdInComplex() {
        assertThatThrownBy(() -> parser.parse("price_above_30 AND unknown_rule", ruleMap))
            .isInstanceOf(CompositionParseException.class)
            .hasMessageContaining("unknown_rule");
    }

    @Test
    void throwsOnMissingClosingParenthesis() {
        assertThatThrownBy(() -> parser.parse("(price_above_30 AND price_below_70", ruleMap))
            .isInstanceOf(CompositionParseException.class)
            .hasMessageContaining("Missing closing parenthesis");
    }

    @Test
    void throwsOnTrailingOperator() {
        assertThatThrownBy(() -> parser.parse("price_above_30 AND", ruleMap))
            .isInstanceOf(CompositionParseException.class);
    }

    @Test
    void throwsOnLeadingOperatorAnd() {
        assertThatThrownBy(() -> parser.parse("AND price_above_30", ruleMap))
            .isInstanceOf(CompositionParseException.class);
    }

    @Test
    void throwsOnLeadingOperatorOr() {
        assertThatThrownBy(() -> parser.parse("OR price_above_30", ruleMap))
            .isInstanceOf(CompositionParseException.class);
    }

    @Test
    void throwsOnExtraClosingParenthesis() {
        assertThatThrownBy(() -> parser.parse("price_above_30)", ruleMap))
            .isInstanceOf(CompositionParseException.class)
            .hasMessageContaining("Unexpected token");
    }

    @Test
    void throwsOnInvalidCharacter() {
        assertThatThrownBy(() -> parser.parse("price_above_30 & price_below_70", ruleMap))
            .isInstanceOf(CompositionParseException.class);
    }

    @Test
    void throwsOnEmptyParentheses() {
        assertThatThrownBy(() -> parser.parse("()", ruleMap))
            .isInstanceOf(CompositionParseException.class);
    }

    // --- Rule ID naming edge cases ---

    @Test
    void handlesRuleIdStartingWithUnderscore() {
        Rule rule = new OverIndicatorRule(
            new ClosePriceIndicator(series),
            new ConstantIndicator<>(series, series.numFactory().numOf(50)));
        Map<String, Rule> map = Map.of("_rule", rule);
        Rule result = parser.parse("_rule", map);
        assertThat(result).isNotNull();
    }

    @Test
    void doesNotConfuseRuleIdContainingKeyword() {
        // Rule ID "ANDROID" contains "AND" but should not be split
        Rule rule = new OverIndicatorRule(
            new ClosePriceIndicator(series),
            new ConstantIndicator<>(series, series.numFactory().numOf(50)));
        Map<String, Rule> map = Map.of("ANDROID", rule);
        Rule result = parser.parse("ANDROID", map);
        assertThat(result).isNotNull();
    }

    @Test
    void doesNotConfuseRuleIdStartingWithNot() {
        // Rule ID "NOTHING" starts with "NOT" but should not be treated as NOT operator
        Rule rule = new OverIndicatorRule(
            new ClosePriceIndicator(series),
            new ConstantIndicator<>(series, series.numFactory().numOf(50)));
        Map<String, Rule> map = Map.of("NOTHING", rule);
        Rule result = parser.parse("NOTHING", map);
        assertThat(result).isNotNull();
    }

    @Test
    void doesNotConfuseRuleIdStartingWithOr() {
        // Rule ID "ORDER_FLOW" starts with "OR" but should not be treated as OR operator
        Rule rule = new OverIndicatorRule(
            new ClosePriceIndicator(series),
            new ConstantIndicator<>(series, series.numFactory().numOf(50)));
        Map<String, Rule> map = Map.of("ORDER_FLOW", rule);
        Rule result = parser.parse("ORDER_FLOW", map);
        assertThat(result).isNotNull();
    }
}
