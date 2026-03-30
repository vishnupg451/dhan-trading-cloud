package vpg.cloudtrading.dhan.controller;

import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;

import vpg.cloudtrading.dhan.client.DhanApiClient;
import vpg.cloudtrading.dhan.model.HistoricalCandleResponse;
import vpg.cloudtrading.dhan.service.AccountManager;
import vpg.cloudtrading.dhan.strategy.ta4j.BacktestResult;
import vpg.cloudtrading.dhan.strategy.ta4j.BacktestService;
import vpg.cloudtrading.dhan.strategy.ta4j.StrategyDefinition;
import vpg.cloudtrading.dhan.strategy.ta4j.StrategyDefinitionStore;

/**
 * REST controller for running backtests against strategy definitions.
 *
 * Validates: Requirements 10.1, 10.3
 */
@RestController
@RequestMapping("/api/backtests")
public class BacktestController {

    private static final Logger log = LoggerFactory.getLogger(BacktestController.class);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final BacktestService backtestService;
    private final StrategyDefinitionStore definitionStore;
    private final DhanApiClient dhanApiClient;
    private final AccountManager accountManager;

    public BacktestController(BacktestService backtestService,
                              StrategyDefinitionStore definitionStore,
                              DhanApiClient dhanApiClient,
                              AccountManager accountManager) {
        this.backtestService = backtestService;
        this.definitionStore = definitionStore;
        this.dhanApiClient = dhanApiClient;
        this.accountManager = accountManager;
    }

    /**
     * Run a backtest with the given strategyId and historical bar data.
     *
     * Request body:
     * {
     *   "strategyId": "my-strategy",
     *   "bars": [
     *     { "open": 100.0, "high": 105.0, "low": 99.0, "close": 103.0, "volume": 1000, "endTime": "2025-01-15T09:30:00" },
     *     ...
     *   ]
     * }
     */
    @PostMapping
    public ResponseEntity<?> runBacktest(@RequestBody BacktestRequest request) {
        if (request == null || request.strategyId() == null || request.strategyId().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "strategyId is required"));
        }

        if (request.bars() == null || request.bars().isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "bars data is required and must not be empty"));
        }

        Optional<StrategyDefinition> definition = definitionStore.load(request.strategyId());
        if (definition.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Strategy definition not found: " + request.strategyId()));
        }

        try {
            BarSeries series = buildBarSeries(request.bars());
            BacktestResult result = backtestService.run(definition.get(), series);

            // Save result to S3
            try {
                backtestService.saveResult(request.strategyId(), result);
            } catch (Exception e) {
                log.warn("Failed to save backtest result to S3: {}", e.getMessage());
                // Don't fail the response — the result is still returned
            }

            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            log.error("Backtest failed for strategy '{}': {}", request.strategyId(), e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Backtest execution failed: " + e.getMessage()));
        }
    }

    private BarSeries buildBarSeries(List<BarData> bars) {
        BarSeries series = new BaseBarSeriesBuilder().withName("backtest-series").build();

        for (BarData bar : bars) {
            ZonedDateTime endTime = bar.endTime() != null
                    ? bar.endTime().atZone(IST)
                    : ZonedDateTime.now(IST);

            series.barBuilder()
                    .timePeriod(Duration.ofMinutes(1))
                    .endTime(endTime.toInstant())
                    .openPrice(bar.open())
                    .highPrice(bar.high())
                    .lowPrice(bar.low())
                    .closePrice(bar.close())
                    .volume(bar.volume())
                    .add();
        }

        return series;
    }

    // --- Request DTOs ---

    public record BacktestRequest(
            String strategyId,
            List<BarData> bars
    ) {}

    public record BarData(
            double open,
            double high,
            double low,
            double close,
            double volume,
            java.time.LocalDateTime endTime
    ) {}

    /**
     * Run a backtest using historical data fetched from Dhan API.
     * If interval is null, fetches daily candles. Otherwise fetches intraday (1/5/15/25/60 min).
     */
    @PostMapping("/historical")
    public ResponseEntity<?> runHistoricalBacktest(@RequestBody HistoricalBacktestRequest request) {
        if (request.strategyId() == null || request.strategyId().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "strategyId is required"));
        }
        if (request.securityId() == null || request.exchangeSegment() == null || request.fromDate() == null || request.toDate() == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "securityId, exchangeSegment, fromDate, and toDate are required"));
        }

        Optional<StrategyDefinition> definition = definitionStore.load(request.strategyId());
        if (definition.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Strategy definition not found: " + request.strategyId()));
        }

        try {
            String instrument = request.instrument() != null ? request.instrument() : "EQUITY";
            int expiryCode = request.expiryCode() != null ? request.expiryCode() : 0;
            String clientId = request.clientId() != null ? request.clientId() : "backtest";

            // Set account context so DhanAuthInterceptor adds auth headers
            var acctCtx = accountManager.getAccountContext(clientId);
            if (acctCtx == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("error", "Client not found or not initialized: " + clientId));
            }
            vpg.cloudtrading.dhan.context.AccountContext.setCurrentContext(acctCtx.getClientId(), acctCtx.getAccessToken());

            HistoricalCandleResponse candles;
            Duration barDuration;

            if (request.interval() == null || request.interval().isBlank()) {
                candles = dhanApiClient.getHistoricalDaily(clientId, request.securityId(),
                        request.exchangeSegment(), instrument, expiryCode,
                        request.fromDate(), request.toDate());
                barDuration = Duration.ofDays(1);
            } else {
                candles = dhanApiClient.getHistoricalIntraday(clientId, request.securityId(),
                        request.exchangeSegment(), instrument, request.interval(),
                        request.fromDate(), request.toDate());
                barDuration = Duration.ofMinutes(Long.parseLong(request.interval()));
            }

            if (candles == null || candles.size() == 0) {
                return ResponseEntity.badRequest().body(Map.of("error", "No candle data returned from Dhan API"));
            }

            BarSeries series = buildBarSeriesFromCandles(candles, barDuration);
            BacktestResult result = backtestService.run(definition.get(), series);

            try {
                backtestService.saveResult(request.strategyId(), result);
            } catch (Exception e) {
                log.warn("Failed to save backtest result to S3: {}", e.getMessage());
            }

            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            log.error("Historical backtest failed for strategy '{}': {}", request.strategyId(), e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Historical backtest failed: " + e.getMessage()));
        } finally {
            vpg.cloudtrading.dhan.context.AccountContext.clearContext();
        }
    }

    private BarSeries buildBarSeriesFromCandles(HistoricalCandleResponse candles, Duration barDuration) {
        BarSeries series = new BaseBarSeriesBuilder().withName("historical-backtest").build();
        for (int i = 0; i < candles.size(); i++) {
            java.time.Instant endTime = java.time.Instant.ofEpochSecond(candles.getTimestamp().get(i));
            series.barBuilder()
                    .timePeriod(barDuration)
                    .endTime(endTime)
                    .openPrice(candles.getOpen().get(i))
                    .highPrice(candles.getHigh().get(i))
                    .lowPrice(candles.getLow().get(i))
                    .closePrice(candles.getClose().get(i))
                    .volume(candles.getVolume().get(i))
                    .add();
        }
        return series;
    }

    public record HistoricalBacktestRequest(
            String strategyId,
            String clientId,
            String securityId,
            String exchangeSegment,
            String instrument,
            String interval,
            Integer expiryCode,
            String fromDate,
            String toDate
    ) {}
}
