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
import org.ta4j.core.indicators.ATRIndicator;
import org.ta4j.core.indicators.MACDIndicator;
import org.ta4j.core.indicators.RSIIndicator;
import org.ta4j.core.indicators.StochasticOscillatorKIndicator;
import org.ta4j.core.indicators.adx.ADXIndicator;
import org.ta4j.core.indicators.averages.EMAIndicator;
import org.ta4j.core.indicators.averages.SMAIndicator;
import org.ta4j.core.indicators.bollinger.BollingerBandsUpperIndicator;
import org.ta4j.core.indicators.volume.OnBalanceVolumeIndicator;
import org.ta4j.core.indicators.volume.VWAPIndicator;
import org.ta4j.core.num.Num;

/**
 * Unit tests for specific indicator registrations in IndicatorRegistry.
 *
 * Validates: Requirements 3.1, 3.2, 3.3, 3.4, 3.5, 3.6
 */
class IndicatorRegistryTest {

    private IndicatorRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new IndicatorRegistry();
        IndicatorRegistrationConfig config = new IndicatorRegistrationConfig(registry, null);
        config.registerAllIndicators();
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

    // --- Registration verification tests ---

    @Test
    void allVolumeIndicatorsAreRegistered() {
        assertThat(registry.isRegistered("OBV")).isTrue();
        assertThat(registry.isRegistered("ACCUMULATION_DISTRIBUTION")).isTrue();
        assertThat(registry.isRegistered("CMF")).isTrue();
        assertThat(registry.isRegistered("CHAIKIN_OSCILLATOR")).isTrue();
        assertThat(registry.isRegistered("MFI")).isTrue();
        assertThat(registry.isRegistered("VWAP")).isTrue();
        assertThat(registry.isRegistered("MVWAP")).isTrue();
    }

    @Test
    void allMovingAverageIndicatorsAreRegistered() {
        assertThat(registry.isRegistered("SMA")).isTrue();
        assertThat(registry.isRegistered("EMA")).isTrue();
        assertThat(registry.isRegistered("WMA")).isTrue();
        assertThat(registry.isRegistered("DOUBLE_EMA")).isTrue();
        assertThat(registry.isRegistered("KAMA")).isTrue();
    }

    @Test
    void allMomentumIndicatorsAreRegistered() {
        assertThat(registry.isRegistered("RSI")).isTrue();
        assertThat(registry.isRegistered("MACD")).isTrue();
        assertThat(registry.isRegistered("STOCHASTIC_K")).isTrue();
        assertThat(registry.isRegistered("STOCHASTIC_D")).isTrue();
        assertThat(registry.isRegistered("CCI")).isTrue();
        assertThat(registry.isRegistered("ROC")).isTrue();
        assertThat(registry.isRegistered("WILLIAMS_R")).isTrue();
    }

    @Test
    void allVolatilityIndicatorsAreRegistered() {
        assertThat(registry.isRegistered("ATR")).isTrue();
        assertThat(registry.isRegistered("BOLLINGER_MIDDLE")).isTrue();
        assertThat(registry.isRegistered("BOLLINGER_UPPER")).isTrue();
        assertThat(registry.isRegistered("BOLLINGER_LOWER")).isTrue();
        assertThat(registry.isRegistered("KELTNER_MIDDLE")).isTrue();
        assertThat(registry.isRegistered("KELTNER_UPPER")).isTrue();
        assertThat(registry.isRegistered("KELTNER_LOWER")).isTrue();
        assertThat(registry.isRegistered("DONCHIAN_MIDDLE")).isTrue();
    }

    @Test
    void allTrendIndicatorsAreRegistered() {
        assertThat(registry.isRegistered("ADX")).isTrue();
        assertThat(registry.isRegistered("AROON_UP")).isTrue();
        assertThat(registry.isRegistered("AROON_DOWN")).isTrue();
        assertThat(registry.isRegistered("ICHIMOKU_SENKOU_A")).isTrue();
        assertThat(registry.isRegistered("ICHIMOKU_SENKOU_B")).isTrue();
    }

    // --- Correct ta4j class verification tests ---

    @Test
    void smaCreatesCorrectTa4jClass() {
        BarSeries series = createTestBarSeries(30);
        Indicator<Num> indicator = registry.createIndicator("SMA", series, Map.of("period", 14), Map.of());
        assertThat(indicator).isInstanceOf(SMAIndicator.class);
    }

    @Test
    void emaCreatesCorrectTa4jClass() {
        BarSeries series = createTestBarSeries(30);
        Indicator<Num> indicator = registry.createIndicator("EMA", series, Map.of("period", 14), Map.of());
        assertThat(indicator).isInstanceOf(EMAIndicator.class);
    }

    @Test
    void rsiCreatesCorrectTa4jClass() {
        BarSeries series = createTestBarSeries(30);
        Indicator<Num> indicator = registry.createIndicator("RSI", series, Map.of("period", 14), Map.of());
        assertThat(indicator).isInstanceOf(RSIIndicator.class);
    }

    @Test
    void obvCreatesCorrectTa4jClass() {
        BarSeries series = createTestBarSeries(30);
        Indicator<Num> indicator = registry.createIndicator("OBV", series, Map.of(), Map.of());
        assertThat(indicator).isInstanceOf(OnBalanceVolumeIndicator.class);
    }

    @Test
    void vwapCreatesCorrectTa4jClass() {
        BarSeries series = createTestBarSeries(30);
        Indicator<Num> indicator = registry.createIndicator("VWAP", series, Map.of("period", 14), Map.of());
        assertThat(indicator).isInstanceOf(VWAPIndicator.class);
    }

    @Test
    void atrCreatesCorrectTa4jClass() {
        BarSeries series = createTestBarSeries(30);
        Indicator<Num> indicator = registry.createIndicator("ATR", series, Map.of("period", 14), Map.of());
        assertThat(indicator).isInstanceOf(ATRIndicator.class);
    }

    @Test
    void bollingerUpperCreatesCorrectTa4jClass() {
        BarSeries series = createTestBarSeries(30);
        Indicator<Num> indicator = registry.createIndicator("BOLLINGER_UPPER", series,
            Map.of("period", 20, "k", 2.0), Map.of());
        assertThat(indicator).isInstanceOf(BollingerBandsUpperIndicator.class);
    }

    @Test
    void adxCreatesCorrectTa4jClass() {
        BarSeries series = createTestBarSeries(30);
        Indicator<Num> indicator = registry.createIndicator("ADX", series,
            Map.of("diPeriod", 14, "adxPeriod", 14), Map.of());
        assertThat(indicator).isInstanceOf(ADXIndicator.class);
    }

    @Test
    void macdCreatesCorrectTa4jClass() {
        BarSeries series = createTestBarSeries(30);
        Indicator<Num> indicator = registry.createIndicator("MACD", series,
            Map.of("shortPeriod", 12, "longPeriod", 26), Map.of());
        assertThat(indicator).isInstanceOf(MACDIndicator.class);
    }

    @Test
    void stochasticKCreatesCorrectTa4jClass() {
        BarSeries series = createTestBarSeries(30);
        Indicator<Num> indicator = registry.createIndicator("STOCHASTIC_K", series,
            Map.of("period", 14), Map.of());
        assertThat(indicator).isInstanceOf(StochasticOscillatorKIndicator.class);
    }

    // --- Metadata verification tests ---

    @Test
    void getAllMetadataReturnsAllRegisteredTypes() {
        Map<String, IndicatorMetadata> metadata = registry.getAllMetadata();
        // 7 volume + 5 MA + 7 momentum + 8 volatility + 5 trend = 32
        assertThat(metadata).hasSize(32);
    }

    @Test
    void smaMetadataHasRequiredParams() {
        IndicatorMetadata meta = registry.getAllMetadata().get("SMA");
        assertThat(meta).isNotNull();
        assertThat(meta.type()).isEqualTo("SMA");
        assertThat(meta.description()).isNotEmpty();
        assertThat(meta.requiredParams()).isNotEmpty();
        assertThat(meta.requiredParams().stream().anyMatch(p -> p.name().equals("period"))).isTrue();
    }

    @Test
    void metadataIsUnmodifiable() {
        assertThatThrownBy(() -> registry.getAllMetadata().put("FAKE", null))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    // --- Error handling test ---

    @Test
    void createIndicatorThrowsForUnknownType() {
        BarSeries series = createTestBarSeries(30);
        assertThatThrownBy(() -> registry.createIndicator("NONEXISTENT", series, Map.of(), Map.of()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("NONEXISTENT");
    }
}
