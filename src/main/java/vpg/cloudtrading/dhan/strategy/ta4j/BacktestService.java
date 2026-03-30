package vpg.cloudtrading.dhan.strategy.ta4j;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseStrategy;
import org.ta4j.core.Indicator;
import org.ta4j.core.Rule;
import org.ta4j.core.Strategy;
import org.ta4j.core.TradingRecord;
import org.ta4j.core.backtest.BarSeriesManager;
import org.ta4j.core.criteria.NumberOfLosingPositionsCriterion;
import org.ta4j.core.criteria.NumberOfPositionsCriterion;
import org.ta4j.core.criteria.NumberOfWinningPositionsCriterion;
import org.ta4j.core.criteria.SharpeRatioCriterion;
import org.ta4j.core.criteria.drawdown.MaximumDrawdownCriterion;
import org.ta4j.core.criteria.pnl.GrossProfitLossRatioCriterion;
import org.ta4j.core.criteria.pnl.NetProfitCriterion;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;
import org.ta4j.core.indicators.helpers.HighPriceIndicator;
import org.ta4j.core.indicators.helpers.LowPriceIndicator;
import org.ta4j.core.indicators.helpers.OpenPriceIndicator;
import org.ta4j.core.indicators.helpers.VolumeIndicator;
import org.ta4j.core.num.Num;

import com.fasterxml.jackson.databind.ObjectMapper;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/**
 * Backtesting service using ta4j's BarSeriesManager.
 * Uses the same indicator/rule instantiation logic as the live Ta4jStrategyEngine
 * to ensure backtest-live parity.
 *
 * Validates: Requirements 10.1, 10.2, 10.3, 10.4, 10.5
 */
@Service
public class BacktestService {

    private static final Logger log = LoggerFactory.getLogger(BacktestService.class);
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final IndicatorRegistry indicatorRegistry;
    private final RuleRegistry ruleRegistry;
    private final CompositionExpressionParser compositionParser;
    private final S3Client s3Client;
    private final ObjectMapper objectMapper;
    private final StrategyDefinitionStoreProperties storeProperties;

    public BacktestService(IndicatorRegistry indicatorRegistry,
                           RuleRegistry ruleRegistry,
                           CompositionExpressionParser compositionParser,
                           S3Client s3Client,
                           ObjectMapper objectMapper,
                           StrategyDefinitionStoreProperties storeProperties) {
        this.indicatorRegistry = indicatorRegistry;
        this.ruleRegistry = ruleRegistry;
        this.compositionParser = compositionParser;
        this.s3Client = s3Client;
        this.objectMapper = objectMapper;
        this.storeProperties = storeProperties;
    }

    /**
     * Runs a backtest of the given strategy definition against historical bar data.
     *
     * @param definition    the strategy definition to backtest
     * @param historicalData the historical bar series
     * @return backtest results with performance metrics
     * @throws IllegalArgumentException if data is insufficient for the strategy's lookback period
     */
    public BacktestResult run(StrategyDefinition definition, BarSeries historicalData) {
        int longestLookback = computeLongestLookback(definition);

        if (historicalData.getBarCount() < longestLookback) {
            throw new IllegalArgumentException(
                    "Insufficient data: bar count " + historicalData.getBarCount()
                            + " is less than the longest indicator lookback period " + longestLookback
                            + ". Provide at least " + longestLookback + " bars.");
        }

        // Instantiate indicators and rules using the same logic as Ta4jStrategyEngine
        Map<String, Indicator<Num>> resolvedIndicators = instantiateIndicators(historicalData, definition);
        Map<String, Rule> entryRuleMap = instantiateRules(definition.entryRules(), resolvedIndicators);
        Map<String, Rule> exitRuleMap = instantiateRules(definition.exitRules(), resolvedIndicators);

        Rule composedEntry = compositionParser.parse(definition.entryComposition(), entryRuleMap);
        Rule composedExit = compositionParser.parse(definition.exitComposition(), exitRuleMap);

        Strategy strategy = new BaseStrategy(definition.strategyId(), composedEntry, composedExit);
        strategy.setUnstableBars(longestLookback);

        // Execute backtest via BarSeriesManager
        BarSeriesManager manager = new BarSeriesManager(historicalData);
        TradingRecord tradingRecord = manager.run(strategy);

        // Compute metrics from the trading record
        return computeResults(definition.strategyId(), historicalData, tradingRecord);
    }

    /**
     * Saves a backtest result to S3.
     * Path: backtests/{strategyId}/{timestamp}.json
     */
    public void saveResult(String strategyId, BacktestResult result) {
        try {
            String json = objectMapper.writeValueAsString(result);
            String timestamp = result.executedAt().format(TIMESTAMP_FORMAT);
            String key = "backtests/" + strategyId + "/" + timestamp + ".json";

            s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(storeProperties.getS3Bucket())
                            .key(key)
                            .contentType("application/json")
                            .build(),
                    RequestBody.fromBytes(json.getBytes(StandardCharsets.UTF_8)));

            log.info("Saved backtest result for strategy '{}' to s3://{}/{}", strategyId, storeProperties.getS3Bucket(), key);
        } catch (Exception e) {
            throw new RuntimeException("Failed to save backtest result for strategy: " + strategyId, e);
        }
    }

    // ----------------------------------------------------------------
    // Indicator/Rule instantiation (mirrors Ta4jStrategyEngine logic)
    // ----------------------------------------------------------------

    private Map<String, Indicator<Num>> instantiateIndicators(BarSeries series, StrategyDefinition definition) {
        Map<String, Indicator<Num>> resolved = new HashMap<>();

        // Built-in price source indicators
        resolved.put("CLOSE", new ClosePriceIndicator(series));
        resolved.put("OPEN", new OpenPriceIndicator(series));
        resolved.put("HIGH", new HighPriceIndicator(series));
        resolved.put("LOW", new LowPriceIndicator(series));
        resolved.put("VOLUME", new VolumeIndicator(series));

        if (definition.indicators() != null) {
            for (IndicatorDefinition indDef : definition.indicators()) {
                Map<String, Object> params = indDef.params() != null ? new HashMap<>(indDef.params()) : new HashMap<>();

                if (indDef.source() != null && !indDef.source().isBlank()) {
                    params.put("source", indDef.source());
                }

                Indicator<Num> indicator = indicatorRegistry.createIndicator(
                        indDef.type(), series, params, resolved);
                resolved.put(indDef.id(), indicator);
            }
        }

        return resolved;
    }

    private Map<String, Rule> instantiateRules(List<RuleDefinition> ruleDefs,
                                                Map<String, Indicator<Num>> resolvedIndicators) {
        Map<String, Rule> ruleMap = new HashMap<>();
        if (ruleDefs == null) {
            return ruleMap;
        }

        for (RuleDefinition ruleDef : ruleDefs) {
            Map<String, Object> params = ruleDef.params() != null ? new HashMap<>(ruleDef.params()) : new HashMap<>();
            Rule rule = ruleRegistry.createRule(ruleDef.type(), params, resolvedIndicators);
            ruleMap.put(ruleDef.id(), rule);
        }

        return ruleMap;
    }

    // ----------------------------------------------------------------
    // Metrics computation
    // ----------------------------------------------------------------

    private BacktestResult computeResults(String strategyId, BarSeries series, TradingRecord record) {
        int totalTrades = safeIntCriterion(new NumberOfPositionsCriterion(), series, record);
        int winningTrades = safeIntCriterion(new NumberOfWinningPositionsCriterion(), series, record);
        int losingTrades = safeIntCriterion(new NumberOfLosingPositionsCriterion(), series, record);

        BigDecimal totalProfitLoss = safeBigDecimalCriterion(new NetProfitCriterion(), series, record);
        BigDecimal maxDrawdown = safeBigDecimalCriterion(new MaximumDrawdownCriterion(), series, record);
        BigDecimal sharpeRatio = safeBigDecimalCriterion(new SharpeRatioCriterion(), series, record);
        BigDecimal profitFactor = safeBigDecimalCriterion(new GrossProfitLossRatioCriterion(), series, record);

        return new BacktestResult(
                strategyId,
                totalTrades,
                winningTrades,
                losingTrades,
                totalProfitLoss,
                maxDrawdown,
                sharpeRatio,
                profitFactor,
                LocalDateTime.now()
        );
    }

    private int safeIntCriterion(org.ta4j.core.AnalysisCriterion criterion,
                                  BarSeries series, TradingRecord record) {
        try {
            Num result = criterion.calculate(series, record);
            return result.intValue();
        } catch (Exception e) {
            log.warn("Criterion {} computation failed: {}", criterion.getClass().getSimpleName(), e.getMessage());
            return 0;
        }
    }

    private BigDecimal safeBigDecimalCriterion(org.ta4j.core.AnalysisCriterion criterion,
                                                BarSeries series, TradingRecord record) {
        try {
            Num result = criterion.calculate(series, record);
            double val = result.doubleValue();
            if (Double.isNaN(val) || Double.isInfinite(val)) {
                return BigDecimal.ZERO;
            }
            return BigDecimal.valueOf(val).setScale(6, RoundingMode.HALF_UP);
        } catch (Exception e) {
            log.warn("Criterion {} computation failed: {}", criterion.getClass().getSimpleName(), e.getMessage());
            return BigDecimal.ZERO;
        }
    }

    // ----------------------------------------------------------------
    // Lookback period computation
    // ----------------------------------------------------------------

    /**
     * Computes the longest lookback period across all indicators in the definition.
     * Examines "period" params and related period params (shortPeriod, longPeriod, etc.).
     */
    int computeLongestLookback(StrategyDefinition definition) {
        int maxPeriod = 1; // minimum 1 bar required

        if (definition.indicators() != null) {
            for (IndicatorDefinition ind : definition.indicators()) {
                if (ind.params() != null) {
                    maxPeriod = Math.max(maxPeriod, extractMaxPeriod(ind.params()));
                }
            }
        }

        return maxPeriod;
    }

    private int extractMaxPeriod(Map<String, Object> params) {
        int max = 0;
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            String key = entry.getKey().toLowerCase();
            if (key.contains("period") && entry.getValue() instanceof Number n) {
                max = Math.max(max, n.intValue());
            }
        }
        return max;
    }
}
