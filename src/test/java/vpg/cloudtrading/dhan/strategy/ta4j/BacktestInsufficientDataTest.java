package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.ZonedDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.ssm.SsmClient;

/**
 * Property 17: Backtest Rejects Insufficient Data
 *
 * For any historical BarSeries with bar count less than the longest indicator
 * lookback period in the StrategyDefinition, the BacktestService SHALL return
 * an error indicating insufficient data.
 *
 * Validates: Requirements 10.5
 */
class BacktestInsufficientDataTest {

    private final BacktestService backtestService;

    BacktestInsufficientDataTest() {
        IndicatorRegistry indicatorRegistry = EngineTestHelper.createIndicatorRegistry();
        RuleRegistry ruleRegistry = EngineTestHelper.createRuleRegistry();
        CompositionExpressionParser parser = new CompositionExpressionParser();
        S3Client s3Client = mock(S3Client.class);
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        StrategyDefinitionStoreProperties props = new StrategyDefinitionStoreProperties(mock(SsmClient.class));

        this.backtestService = new BacktestService(
                indicatorRegistry, ruleRegistry, parser, s3Client, objectMapper, props);
    }

    /**
     * Strategy: SMA(5) crossover. Lookback = 5.
     * Generate series with fewer bars than the lookback period.
     * The service must reject with an IllegalArgumentException.
     *
     * Validates: Requirements 10.5
     */
    @Property(tries = 100)
    void backtestRejectsInsufficientData(
            @ForAll("shortBarSeries") BarSeries series) {

        StrategyDefinition definition = EngineTestHelper.simpleSmaCrossoverDefinition("backtest-insufficient-test");

        // The longest lookback for SMA(5) is 5
        int longestLookback = backtestService.computeLongestLookback(definition);

        // Verify our generator produces series shorter than the lookback
        assertThat(series.getBarCount())
                .as("Generated series should have fewer bars than lookback period %d", longestLookback)
                .isLessThan(longestLookback);

        assertThatThrownBy(() -> backtestService.run(definition, series))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Insufficient data");
    }

    /**
     * Generates a short BarSeries with 1 to 4 bars (less than SMA(5) lookback of 5).
     */
    @Provide
    Arbitrary<BarSeries> shortBarSeries() {
        Arbitrary<Double> basePrices = Arbitraries.doubles().between(50.0, 200.0);
        Arbitrary<Integer> lengths = Arbitraries.integers().between(1, 4);

        return Combinators.combine(basePrices, lengths)
                .as((basePrice, length) -> {
                    BarSeries series = new BaseBarSeriesBuilder()
                            .withName("short-test-series")
                            .build();
                    ZonedDateTime time = ZonedDateTime.of(
                            2025, 1, 15, 9, 30, 0, 0, EngineTestHelper.IST);

                    for (int i = 0; i < length; i++) {
                        double close = basePrice + i;
                        series.barBuilder()
                                .timePeriod(Duration.ofMinutes(1))
                                .endTime(time.toInstant())
                                .openPrice(close)
                                .highPrice(close + 1)
                                .lowPrice(close - 1)
                                .closePrice(close)
                                .volume(1000.0)
                                .add();
                        time = time.plusMinutes(1);
                    }
                    return series;
                });
    }
}
