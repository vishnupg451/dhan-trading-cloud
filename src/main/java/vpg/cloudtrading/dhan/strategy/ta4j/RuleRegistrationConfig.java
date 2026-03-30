package vpg.cloudtrading.dhan.strategy.ta4j;

import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Configuration;
import org.ta4j.core.Indicator;
import org.ta4j.core.Trade;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;
import org.ta4j.core.indicators.helpers.ConstantIndicator;
import org.ta4j.core.indicators.helpers.HighPriceIndicator;
import org.ta4j.core.indicators.helpers.LowPriceIndicator;
import org.ta4j.core.indicators.helpers.OpenPriceIndicator;
import org.ta4j.core.indicators.helpers.VolumeIndicator;
import org.ta4j.core.num.Num;
import org.ta4j.core.rules.BooleanRule;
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

import jakarta.annotation.PostConstruct;

@Configuration
public class RuleRegistrationConfig {

    private final RuleRegistry registry;

    public RuleRegistrationConfig(RuleRegistry registry) {
        this.registry = registry;
    }

    @PostConstruct
    public void registerAllRules() {
        registerComparisonRules();
        registerRiskManagementRules();
        registerBooleanCompositionRules();
    }

    // --- Helper methods ---

    /**
     * Resolves a param value to an Indicator. The value can be:
     * - A String matching a built-in price source (CLOSE, OPEN, HIGH, LOW, VOLUME)
     * - A String matching an indicator ID in the resolvedIndicators map
     * - A Number (wrapped in a ConstantIndicator)
     */
    private Indicator<Num> resolveIndicatorParam(String paramName, Map<String, Object> params,
                                                  Map<String, Indicator<Num>> resolved) {
        Object val = params.get(paramName);
        if (val == null) {
            throw new IllegalArgumentException("Missing required param: " + paramName);
        }
        if (val instanceof Number n) {
            // Need a BarSeries to create ConstantIndicator — get it from any resolved indicator
            Indicator<Num> any = resolved.values().stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                    "Cannot create constant indicator: no resolved indicators available for BarSeries"));
            return new ConstantIndicator<>(any.getBarSeries(), any.getBarSeries().numFactory().numOf(n.doubleValue()));
        }
        String ref = val.toString();
        return switch (ref) {
            case "OPEN" -> {
                Indicator<Num> any = getAnyIndicator(resolved);
                yield new OpenPriceIndicator(any.getBarSeries());
            }
            case "HIGH" -> {
                Indicator<Num> any = getAnyIndicator(resolved);
                yield new HighPriceIndicator(any.getBarSeries());
            }
            case "LOW" -> {
                Indicator<Num> any = getAnyIndicator(resolved);
                yield new LowPriceIndicator(any.getBarSeries());
            }
            case "CLOSE" -> {
                Indicator<Num> any = getAnyIndicator(resolved);
                yield new ClosePriceIndicator(any.getBarSeries());
            }
            case "VOLUME" -> {
                Indicator<Num> any = getAnyIndicator(resolved);
                yield new VolumeIndicator(any.getBarSeries());
            }
            default -> {
                Indicator<Num> indicator = resolved.get(ref);
                if (indicator == null) {
                    throw new IllegalArgumentException("Unknown indicator reference: " + ref);
                }
                yield indicator;
            }
        };
    }

    private Indicator<Num> getAnyIndicator(Map<String, Indicator<Num>> resolved) {
        return resolved.values().stream().findFirst()
            .orElseThrow(() -> new IllegalArgumentException(
                "Cannot resolve price source: no resolved indicators available for BarSeries"));
    }

    private int getIntParam(Map<String, Object> params, String name, int defaultValue) {
        Object val = params.get(name);
        if (val == null) return defaultValue;
        if (val instanceof Number n) return n.intValue();
        return Integer.parseInt(val.toString());
    }

    private double getDoubleParam(Map<String, Object> params, String name, double defaultValue) {
        Object val = params.get(name);
        if (val == null) return defaultValue;
        if (val instanceof Number n) return n.doubleValue();
        return Double.parseDouble(val.toString());
    }

    // --- Comparison Rules (Requirement 4.1) ---

    private void registerComparisonRules() {
        registry.register("CROSSED_UP",
            (params, resolved) -> {
                Indicator<Num> left = resolveIndicatorParam("left", params, resolved);
                Indicator<Num> right = resolveIndicatorParam("right", params, resolved);
                return new CrossedUpIndicatorRule(left, right);
            },
            new RuleMetadata("CROSSED_UP", "Left indicator crosses above right indicator", List.of(
                new ParamMetadata("left", "indicatorRef", "Left indicator ID or price source", true),
                new ParamMetadata("right", "indicatorRef", "Right indicator ID, price source, or numeric constant", true)
            ))
        );

        registry.register("CROSSED_DOWN",
            (params, resolved) -> {
                Indicator<Num> left = resolveIndicatorParam("left", params, resolved);
                Indicator<Num> right = resolveIndicatorParam("right", params, resolved);
                return new CrossedDownIndicatorRule(left, right);
            },
            new RuleMetadata("CROSSED_DOWN", "Left indicator crosses below right indicator", List.of(
                new ParamMetadata("left", "indicatorRef", "Left indicator ID or price source", true),
                new ParamMetadata("right", "indicatorRef", "Right indicator ID, price source, or numeric constant", true)
            ))
        );

        registry.register("OVER",
            (params, resolved) -> {
                Indicator<Num> left = resolveIndicatorParam("left", params, resolved);
                Indicator<Num> right = resolveIndicatorParam("right", params, resolved);
                return new OverIndicatorRule(left, right);
            },
            new RuleMetadata("OVER", "Left indicator is over right indicator", List.of(
                new ParamMetadata("left", "indicatorRef", "Left indicator ID or price source", true),
                new ParamMetadata("right", "indicatorRef", "Right indicator ID, price source, or numeric constant", true)
            ))
        );

        registry.register("UNDER",
            (params, resolved) -> {
                Indicator<Num> left = resolveIndicatorParam("left", params, resolved);
                Indicator<Num> right = resolveIndicatorParam("right", params, resolved);
                return new UnderIndicatorRule(left, right);
            },
            new RuleMetadata("UNDER", "Left indicator is under right indicator", List.of(
                new ParamMetadata("left", "indicatorRef", "Left indicator ID or price source", true),
                new ParamMetadata("right", "indicatorRef", "Right indicator ID, price source, or numeric constant", true)
            ))
        );

        registry.register("IS_EQUAL",
            (params, resolved) -> {
                Indicator<Num> left = resolveIndicatorParam("left", params, resolved);
                Indicator<Num> right = resolveIndicatorParam("right", params, resolved);
                return new IsEqualRule(left, right);
            },
            new RuleMetadata("IS_EQUAL", "Left indicator equals right indicator", List.of(
                new ParamMetadata("left", "indicatorRef", "Left indicator ID or price source", true),
                new ParamMetadata("right", "indicatorRef", "Right indicator ID, price source, or numeric constant", true)
            ))
        );

        registry.register("IS_HIGHEST",
            (params, resolved) -> {
                Indicator<Num> indicator = resolveIndicatorParam("indicator", params, resolved);
                int period = getIntParam(params, "period", 14);
                return new IsHighestRule(indicator, period);
            },
            new RuleMetadata("IS_HIGHEST", "Indicator is at its highest value over period", List.of(
                new ParamMetadata("indicator", "indicatorRef", "Indicator ID or price source", true),
                new ParamMetadata("period", "int", "Lookback period", true)
            ))
        );

        registry.register("IS_LOWEST",
            (params, resolved) -> {
                Indicator<Num> indicator = resolveIndicatorParam("indicator", params, resolved);
                int period = getIntParam(params, "period", 14);
                return new IsLowestRule(indicator, period);
            },
            new RuleMetadata("IS_LOWEST", "Indicator is at its lowest value over period", List.of(
                new ParamMetadata("indicator", "indicatorRef", "Indicator ID or price source", true),
                new ParamMetadata("period", "int", "Lookback period", true)
            ))
        );
    }

    // --- Risk Management Rules (Requirement 4.2) ---

    private void registerRiskManagementRules() {
        registry.register("STOP_LOSS",
            (params, resolved) -> {
                Indicator<Num> closePrice = resolveIndicatorParam("closePrice", params, resolved);
                double lossPercentage = getDoubleParam(params, "lossPercentage", 2.0);
                return new StopLossRule(closePrice, lossPercentage);
            },
            new RuleMetadata("STOP_LOSS", "Triggers when price drops by loss percentage from entry", List.of(
                new ParamMetadata("closePrice", "indicatorRef", "Close price indicator ID", true),
                new ParamMetadata("lossPercentage", "double", "Loss percentage threshold", true)
            ))
        );

        registry.register("STOP_GAIN",
            (params, resolved) -> {
                Indicator<Num> closePrice = resolveIndicatorParam("closePrice", params, resolved);
                double gainPercentage = getDoubleParam(params, "gainPercentage", 2.0);
                return new StopGainRule(closePrice, gainPercentage);
            },
            new RuleMetadata("STOP_GAIN", "Triggers when price rises by gain percentage from entry", List.of(
                new ParamMetadata("closePrice", "indicatorRef", "Close price indicator ID", true),
                new ParamMetadata("gainPercentage", "double", "Gain percentage threshold", true)
            ))
        );

        registry.register("TRAILING_STOP_LOSS",
            (params, resolved) -> {
                Indicator<Num> closePrice = resolveIndicatorParam("closePrice", params, resolved);
                double lossPercentage = getDoubleParam(params, "lossPercentage", 2.0);
                return new TrailingStopLossRule(closePrice, closePrice.getBarSeries().numFactory().numOf(lossPercentage / 100.0));
            },
            new RuleMetadata("TRAILING_STOP_LOSS", "Trailing stop loss that follows price up", List.of(
                new ParamMetadata("closePrice", "indicatorRef", "Close price indicator ID", true),
                new ParamMetadata("lossPercentage", "double", "Trailing loss percentage", true)
            ))
        );

        registry.register("WAIT_FOR",
            (params, resolved) -> {
                int bars = getIntParam(params, "bars", 5);
                // WaitForRule waits N bars after a trade of the given type.
                // Default to BUY — the engine can override at composition time.
                return new WaitForRule(Trade.TradeType.BUY, bars);
            },
            new RuleMetadata("WAIT_FOR", "Waits for a number of bars after a rule triggers", List.of(
                new ParamMetadata("bars", "int", "Number of bars to wait", true)
            ))
        );
    }

    // --- Boolean Composition Rules (Requirement 4.3) ---

    private void registerBooleanCompositionRules() {
        registry.register("AND",
            (params, resolved) -> {
                // AND composition is typically handled at the composition expression level,
                // but registered here for completeness and metadata discovery.
                return BooleanRule.TRUE;
            },
            new RuleMetadata("AND", "Logical AND of two rules", List.of(
                new ParamMetadata("left", "ruleRef", "Left rule ID", true),
                new ParamMetadata("right", "ruleRef", "Right rule ID", true)
            ))
        );

        registry.register("OR",
            (params, resolved) -> {
                // OR composition is typically handled at the composition expression level.
                return BooleanRule.TRUE;
            },
            new RuleMetadata("OR", "Logical OR of two rules", List.of(
                new ParamMetadata("left", "ruleRef", "Left rule ID", true),
                new ParamMetadata("right", "ruleRef", "Right rule ID", true)
            ))
        );

        registry.register("NOT",
            (params, resolved) -> {
                // NOT composition is typically handled at the composition expression level.
                return new NotRule(BooleanRule.TRUE);
            },
            new RuleMetadata("NOT", "Logical NOT of a rule", List.of(
                new ParamMetadata("rule", "ruleRef", "Rule ID to negate", true)
            ))
        );
    }
}
