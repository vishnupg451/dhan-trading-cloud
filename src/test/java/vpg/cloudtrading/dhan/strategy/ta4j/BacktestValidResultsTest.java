package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.ZonedDateTime;

import static org.assertj.core.api.Assertions.assertThat;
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
 * Property 16: Backtest Produces Valid Results for Sufficient Data
 *
 * For any valid StrategyDefinition and historical BarSeries with bar count
 * greater than or equal to the longest indicator lookback period, the
 * BacktestService SHALL return a BacktestResult with all fields populated
 * and winningTrades + losingTrades <= totalTrades.
 *
 * Validates: Requirements 10.1, 10.2
 */
class BacktestValidResultsTest {

    private final BacktestService backtestService;

    BacktestValidResultsTest() {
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
     * We generate series with length >= 10 (well above lookback) with a price
     * pattern that includes both upward and downward movements to potentially
     * trigger entry/exit signals.
     *
     * Validates: Requirements 10.1, 10.2
     */
    @Property(tries = 100)
    void backtestProducesValidResultsForSufficientData(
            @ForAll("barSeriesWithLength") BarSeries series) {

        StrategyDefinition definition = EngineTestHelper.simpleSmaCrossoverDefinition("backtest-valid-test");

        BacktestResult result = backtestService.run(definition, series);

        // All fields must be populated (non-null)
        assertThat(result).isNotNull();
        assertThat(result.strategyId()).isEqualTo("backtest-valid-test");
        assertThat(result.totalProfitLoss()).isNotNull();
        assertThat(result.maxDrawdown()).isNotNull();
        assertThat(result.sharpeRatio()).isNotNull();
        assertThat(result.profitFactor()).isNotNull();
        assertThat(result.executedAt()).isNotNull();

        // Core invariant: winningTrades + losingTrades <= totalTrades
        assertThat(result.winningTrades() + result.losingTrades())
                .as("winningTrades (%d) + losingTrades (%d) must be <= totalTrades (%d)",
                        result.winningTrades(), result.losingTrades(), result.totalTrades())
                .isLessThanOrEqualTo(result.totalTrades());

        // All trade counts must be non-negative
        assertThat(result.totalTrades()).isGreaterThanOrEqualTo(0);
        assertThat(result.winningTrades()).isGreaterThanOrEqualTo(0);
        assertThat(result.losingTrades()).isGreaterThanOrEqualTo(0);
    }

    /**
     * Generates a BarSeries with length between 10 and 60 bars.
     * Prices oscillate around a base with random amplitude to create
     * crossover opportunities for the SMA(5) strategy.
     */
    @Provide
    Arbitrary<BarSeries> barSeriesWithLength() {
        Arbitrary<Double> basePrices = Arbitraries.doubles().between(50.0, 200.0);
        Arbitrary<Integer> lengths = Arbitraries.integers().between(10, 60);
        Arbitrary<Double> amplitudes = Arbitraries.doubles().between(2.0, 15.0);

        return Combinators.combine(basePrices, lengths, amplitudes)
                .as((basePrice, length, amplitude) -> {
                    BarSeries series = new BaseBarSeriesBuilder()
                            .withName("backtest-test-series")
                            .build();
                    ZonedDateTime time = ZonedDateTime.of(
                            2025, 1, 15, 9, 30, 0, 0, EngineTestHelper.IST);

                    for (int i = 0; i < length; i++) {
                        // Oscillating price pattern to create crossover signals
                        double oscillation = amplitude * Math.sin(i * 0.5);
                        double close = basePrice + oscillation;
                        double high = close + Math.abs(amplitude * 0.3);
                        double low = close - Math.abs(amplitude * 0.3);

                        series.barBuilder()
                                .timePeriod(Duration.ofMinutes(1))
                                .endTime(time.toInstant())
                                .openPrice(close - oscillation * 0.1)
                                .highPrice(high)
                                .lowPrice(low)
                                .closePrice(close)
                                .volume(1000.0 + i * 10)
                                .add();
                        time = time.plusMinutes(1);
                    }
                    return series;
                });
    }
}
