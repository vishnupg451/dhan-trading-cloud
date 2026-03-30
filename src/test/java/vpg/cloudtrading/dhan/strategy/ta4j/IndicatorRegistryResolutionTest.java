package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;
import org.ta4j.core.Indicator;
import org.ta4j.core.num.Num;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Property 3: Indicator Registry Resolution
 *
 * For any indicator type string:
 * - If the string is registered in the IndicatorRegistry, then createIndicator()
 *   SHALL return a non-null Indicator&lt;Num&gt; instance
 * - If the string is NOT registered, then createIndicator() SHALL throw an
 *   IllegalArgumentException identifying the unrecognized type
 *
 * Validates: Requirements 1.2, 1.4, 9.1
 */
// Feature: ta4j-strategy-engine, Property 3: Indicator Registry Resolution
class IndicatorRegistryResolutionTest {

    private final IndicatorRegistry registry;

    IndicatorRegistryResolutionTest() {
        registry = new IndicatorRegistry();
        IndicatorRegistrationConfig config = new IndicatorRegistrationConfig(registry, null);
        config.registerAllIndicators();
    }

    @Property(tries = 100)
    void registeredIndicatorTypesResolveToNonNull(@ForAll("registeredTypes") String type) {
        BarSeries series = createTestBarSeries(60);
        Map<String, Object> params = getDefaultParams(type);
        Map<String, Indicator<Num>> resolved = Map.of();

        Indicator<Num> indicator = registry.createIndicator(type, series, params, resolved);
        assertThat(indicator).isNotNull();
    }

    @Property(tries = 100)
    void unregisteredIndicatorTypesThrowException(@ForAll("unregisteredTypes") String type) {
        BarSeries series = createTestBarSeries(30);

        assertThatThrownBy(() -> registry.createIndicator(type, series, Map.of(), Map.of()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining(type);
    }

    @Provide
    Arbitrary<String> registeredTypes() {
        Set<String> types = registry.getAllMetadata().keySet();
        return Arbitraries.of(new ArrayList<>(types));
    }

    @Provide
    Arbitrary<String> unregisteredTypes() {
        Set<String> registered = registry.getAllMetadata().keySet();
        return Arbitraries.strings()
            .alpha()
            .ofMinLength(3)
            .ofMaxLength(20)
            .filter(s -> !registered.contains(s));
    }

    private BarSeries createTestBarSeries(int barCount) {
        BarSeries series = new BaseBarSeriesBuilder().withName("test").build();
        Instant time = Instant.now().minus(Duration.ofDays(barCount));
        Random random = new Random(42);
        for (int i = 0; i < barCount; i++) {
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

    private Map<String, Object> getDefaultParams(String type) {
        Map<String, Object> params = new HashMap<>();
        switch (type) {
            case "SMA", "EMA", "WMA", "DOUBLE_EMA", "RSI", "ROC" -> params.put("period", 14);
            case "KAMA" -> { params.put("period", 10); params.put("fastSC", 2); params.put("slowSC", 30); }
            case "MACD" -> { params.put("shortPeriod", 12); params.put("longPeriod", 26); }
            case "CMF", "MFI", "VWAP", "CCI", "ATR", "STOCHASTIC_K", "WILLIAMS_R" -> params.put("period", 14);
            case "CHAIKIN_OSCILLATOR" -> { params.put("shortPeriod", 3); params.put("longPeriod", 10); }
            case "MVWAP" -> { params.put("vwapPeriod", 14); params.put("mvwapPeriod", 14); }
            case "STOCHASTIC_D" -> params.put("kPeriod", 14);
            case "BOLLINGER_MIDDLE", "BOLLINGER_UPPER", "BOLLINGER_LOWER" -> { params.put("period", 20); params.put("k", 2.0); }
            case "KELTNER_MIDDLE" -> params.put("period", 20);
            case "KELTNER_UPPER", "KELTNER_LOWER" -> { params.put("period", 20); params.put("ratio", 2.0); params.put("atrPeriod", 14); }
            case "DONCHIAN_MIDDLE" -> params.put("period", 20);
            case "ADX" -> { params.put("diPeriod", 14); params.put("adxPeriod", 14); }
            case "AROON_UP", "AROON_DOWN" -> params.put("period", 25);
            case "ICHIMOKU_SENKOU_A" -> { params.put("tenkanPeriod", 9); params.put("kijunPeriod", 26); }
            case "ICHIMOKU_SENKOU_B" -> params.put("period", 52);
            // OBV, ACCUMULATION_DISTRIBUTION need no params
        }
        return params;
    }
}
