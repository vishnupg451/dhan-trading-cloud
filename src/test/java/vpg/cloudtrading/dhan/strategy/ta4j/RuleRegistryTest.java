package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;
import org.ta4j.core.Indicator;
import org.ta4j.core.Rule;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;
import org.ta4j.core.num.Num;
import org.ta4j.core.rules.CrossedDownIndicatorRule;
import org.ta4j.core.rules.CrossedUpIndicatorRule;
import org.ta4j.core.rules.IsEqualRule;
import org.ta4j.core.rules.IsHighestRule;
import org.ta4j.core.rules.IsLowestRule;
import org.ta4j.core.rules.NotRule;
import org.ta4j.core.rules.OverIndicatorRule;
import org.ta4j.core.rules.StopGainRule;
import org.ta4j.core.rules.StopLossRule;
import org.ta4j.core.rules.TrailingStopLossRule;
import org.ta4j.core.rules.UnderIndicatorRule;
import org.ta4j.core.rules.WaitForRule;

/**
 * Unit tests for RuleRegistry rule registrations.
 *
 * Validates: Requirements 4.1, 4.2, 4.5
 */
class RuleRegistryTest {

    private RuleRegistry registry;
    private BarSeries series;
    private Map<String, Indicator<Num>> resolved;

    @BeforeEach
    void setUp() {
        registry = new RuleRegistry();
        RuleRegistrationConfig config = new RuleRegistrationConfig(registry);
        config.registerAllRules();

        series = createTestBarSeries(30);
        ClosePriceIndicator closePrice = new ClosePriceIndicator(series);
        resolved = Map.of("close", closePrice);
    }

    private BarSeries createTestBarSeries(int barCount) {
        BarSeries result = new BaseBarSeriesBuilder().withName("test").build();
        Instant time = Instant.now().minus(Duration.ofDays(barCount));
        Random random = new Random(42);
        for (int i = 0; i < barCount; i++) {
            double close = 100 + random.nextDouble() * 50;
            double open = close + (random.nextDouble() - 0.5) * 5;
            double high = Math.max(open, close) + random.nextDouble() * 3;
            double low = Math.min(open, close) - random.nextDouble() * 3;
            double volume = 1000 + random.nextDouble() * 10000;
            result.barBuilder()
                .timePeriod(Duration.ofMinutes(5))
                .endTime(time.plus(Duration.ofMinutes(5L * (i + 1))))
                .openPrice(open)
                .highPrice(high)
                .lowPrice(low)
                .closePrice(close)
                .volume(volume)
                .add();
        }
        return result;
    }

    // --- Registration verification tests ---

    @Test
    void allComparisonRulesAreRegistered() {
        assertThat(registry.isRegistered("CROSSED_UP")).isTrue();
        assertThat(registry.isRegistered("CROSSED_DOWN")).isTrue();
        assertThat(registry.isRegistered("OVER")).isTrue();
        assertThat(registry.isRegistered("UNDER")).isTrue();
        assertThat(registry.isRegistered("IS_EQUAL")).isTrue();
        assertThat(registry.isRegistered("IS_HIGHEST")).isTrue();
        assertThat(registry.isRegistered("IS_LOWEST")).isTrue();
    }

    @Test
    void allRiskManagementRulesAreRegistered() {
        assertThat(registry.isRegistered("STOP_LOSS")).isTrue();
        assertThat(registry.isRegistered("STOP_GAIN")).isTrue();
        assertThat(registry.isRegistered("TRAILING_STOP_LOSS")).isTrue();
        assertThat(registry.isRegistered("WAIT_FOR")).isTrue();
    }

    @Test
    void allBooleanCompositionRulesAreRegistered() {
        assertThat(registry.isRegistered("AND")).isTrue();
        assertThat(registry.isRegistered("OR")).isTrue();
        assertThat(registry.isRegistered("NOT")).isTrue();
    }

    // --- Correct ta4j class verification tests ---

    @Test
    void crossedUpCreatesCorrectTa4jClass() {
        Rule rule = registry.createRule("CROSSED_UP",
            Map.of("left", "close", "right", "close"), resolved);
        assertThat(rule).isInstanceOf(CrossedUpIndicatorRule.class);
    }

    @Test
    void crossedDownCreatesCorrectTa4jClass() {
        Rule rule = registry.createRule("CROSSED_DOWN",
            Map.of("left", "close", "right", "close"), resolved);
        assertThat(rule).isInstanceOf(CrossedDownIndicatorRule.class);
    }

    @Test
    void overCreatesCorrectTa4jClass() {
        Rule rule = registry.createRule("OVER",
            Map.of("left", "close", "right", "close"), resolved);
        assertThat(rule).isInstanceOf(OverIndicatorRule.class);
    }

    @Test
    void underCreatesCorrectTa4jClass() {
        Rule rule = registry.createRule("UNDER",
            Map.of("left", "close", "right", "close"), resolved);
        assertThat(rule).isInstanceOf(UnderIndicatorRule.class);
    }

    @Test
    void isEqualCreatesCorrectTa4jClass() {
        Rule rule = registry.createRule("IS_EQUAL",
            Map.of("left", "close", "right", "close"), resolved);
        assertThat(rule).isInstanceOf(IsEqualRule.class);
    }

    @Test
    void isHighestCreatesCorrectTa4jClass() {
        Rule rule = registry.createRule("IS_HIGHEST",
            Map.of("indicator", "close", "period", 14), resolved);
        assertThat(rule).isInstanceOf(IsHighestRule.class);
    }

    @Test
    void isLowestCreatesCorrectTa4jClass() {
        Rule rule = registry.createRule("IS_LOWEST",
            Map.of("indicator", "close", "period", 14), resolved);
        assertThat(rule).isInstanceOf(IsLowestRule.class);
    }

    @Test
    void stopLossCreatesCorrectTa4jClass() {
        Rule rule = registry.createRule("STOP_LOSS",
            Map.of("closePrice", "close", "lossPercentage", 2.0), resolved);
        assertThat(rule).isInstanceOf(StopLossRule.class);
    }

    @Test
    void stopGainCreatesCorrectTa4jClass() {
        Rule rule = registry.createRule("STOP_GAIN",
            Map.of("closePrice", "close", "gainPercentage", 3.0), resolved);
        assertThat(rule).isInstanceOf(StopGainRule.class);
    }

    @Test
    void trailingStopLossCreatesCorrectTa4jClass() {
        Rule rule = registry.createRule("TRAILING_STOP_LOSS",
            Map.of("closePrice", "close", "lossPercentage", 1.5), resolved);
        assertThat(rule).isInstanceOf(TrailingStopLossRule.class);
    }

    @Test
    void waitForCreatesCorrectTa4jClass() {
        Rule rule = registry.createRule("WAIT_FOR",
            Map.of("bars", 5), resolved);
        assertThat(rule).isInstanceOf(WaitForRule.class);
    }

    @Test
    void notCreatesCorrectTa4jClass() {
        Rule rule = registry.createRule("NOT", Map.of(), resolved);
        assertThat(rule).isInstanceOf(NotRule.class);
    }

    // --- Indicator ID resolution tests ---

    @Test
    void comparisonRuleResolvesIndicatorIdFromParams() {
        // "close" is resolved from the resolved map, not a built-in source
        Rule rule = registry.createRule("OVER",
            Map.of("left", "close", "right", "close"), resolved);
        assertThat(rule).isNotNull();
    }

    @Test
    void comparisonRuleResolvesBuiltInPriceSource() {
        // "CLOSE" is a built-in price source, resolved without being in the map
        Rule rule = registry.createRule("OVER",
            Map.of("left", "CLOSE", "right", "CLOSE"), resolved);
        assertThat(rule).isInstanceOf(OverIndicatorRule.class);
    }

    @Test
    void comparisonRuleResolvesNumericConstant() {
        // Numeric right-hand side should be wrapped in ConstantIndicator
        Rule rule = registry.createRule("OVER",
            Map.of("left", "close", "right", 30), resolved);
        assertThat(rule).isInstanceOf(OverIndicatorRule.class);
    }

    @Test
    void ruleThrowsForUnknownIndicatorReference() {
        assertThatThrownBy(() -> registry.createRule("OVER",
            Map.of("left", "nonexistent", "right", "close"), resolved))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("nonexistent");
    }

    @Test
    void ruleThrowsForMissingRequiredParam() {
        assertThatThrownBy(() -> registry.createRule("CROSSED_UP",
            Map.of("left", "close"), resolved))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("right");
    }

    // --- Metadata verification tests ---

    @Test
    void getAllMetadataReturnsAllRegisteredTypes() {
        Map<String, RuleMetadata> metadata = registry.getAllMetadata();
        // 7 comparison + 4 risk management + 3 boolean = 14
        assertThat(metadata).hasSize(14);
    }

    @Test
    void crossedUpMetadataHasRequiredParams() {
        RuleMetadata meta = registry.getAllMetadata().get("CROSSED_UP");
        assertThat(meta).isNotNull();
        assertThat(meta.type()).isEqualTo("CROSSED_UP");
        assertThat(meta.description()).isNotEmpty();
        assertThat(meta.requiredParams()).hasSize(2);
        assertThat(meta.requiredParams().stream().anyMatch(p -> p.name().equals("left"))).isTrue();
        assertThat(meta.requiredParams().stream().anyMatch(p -> p.name().equals("right"))).isTrue();
    }

    @Test
    void stopLossMetadataHasRequiredParams() {
        RuleMetadata meta = registry.getAllMetadata().get("STOP_LOSS");
        assertThat(meta).isNotNull();
        assertThat(meta.type()).isEqualTo("STOP_LOSS");
        assertThat(meta.requiredParams()).isNotEmpty();
        assertThat(meta.requiredParams().stream().anyMatch(p -> p.name().equals("closePrice"))).isTrue();
        assertThat(meta.requiredParams().stream().anyMatch(p -> p.name().equals("lossPercentage"))).isTrue();
    }

    @Test
    void waitForMetadataHasRequiredParams() {
        RuleMetadata meta = registry.getAllMetadata().get("WAIT_FOR");
        assertThat(meta).isNotNull();
        assertThat(meta.requiredParams().stream().anyMatch(p -> p.name().equals("bars"))).isTrue();
    }

    @Test
    void metadataIsUnmodifiable() {
        assertThatThrownBy(() -> registry.getAllMetadata().put("FAKE", null))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    // --- Error handling tests ---

    @Test
    void createRuleThrowsForUnknownType() {
        assertThatThrownBy(() -> registry.createRule("NONEXISTENT", Map.of(), resolved))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("NONEXISTENT");
    }

    @Test
    void unregisteredTypeReturnsFalse() {
        assertThat(registry.isRegistered("NONEXISTENT")).isFalse();
    }
}
