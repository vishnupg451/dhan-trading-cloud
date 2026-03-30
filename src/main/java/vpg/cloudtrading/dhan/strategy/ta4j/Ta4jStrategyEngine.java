package vpg.cloudtrading.dhan.strategy.ta4j;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.ta4j.core.Bar;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseStrategy;
import org.ta4j.core.Indicator;
import org.ta4j.core.Rule;
import org.ta4j.core.Strategy;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;
import org.ta4j.core.num.Num;

import vpg.cloudtrading.dhan.model.OrderRequest;
import vpg.cloudtrading.dhan.model.OrderResponse;
import vpg.cloudtrading.dhan.model.OrderType;
import vpg.cloudtrading.dhan.model.ProductType;
import vpg.cloudtrading.dhan.model.TransactionType;
import vpg.cloudtrading.dhan.service.OrderManagementService;
import vpg.cloudtrading.dhan.strategy.StrategyConfig;
import vpg.cloudtrading.dhan.strategy.StrategyMetrics;
import vpg.cloudtrading.dhan.strategy.StrategyStatus;
import vpg.cloudtrading.dhan.strategy.TradingStrategy;
import vpg.cloudtrading.dhan.websocket.SubscriptionMode;
import vpg.cloudtrading.dhan.websocket.SubscriptionRequest;
import vpg.cloudtrading.dhan.websocket.WebSocketHandler;

/**
 * Ta4j-based strategy engine that interprets JSON strategy definitions at runtime.
 * 
 * <p>Each instance wraps one {@link StrategyDefinition} and manages its own ta4j
 * {@link Strategy}, {@link BarSeries}, and position state per instrument.</p>
 */
public class Ta4jStrategyEngine implements TradingStrategy, BarListener {

    private static final Logger log = LoggerFactory.getLogger(Ta4jStrategyEngine.class);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private static final java.util.Set<String> DEPTH_INDICATOR_TYPES = java.util.Set.of(
            "ORDER_BOOK_IMBALANCE", "BID_ASK_SPREAD");

    private final StrategyDefinition definition;
    private final IndicatorRegistry indicatorRegistry;
    private final RuleRegistry ruleRegistry;
    private final CompositionExpressionParser compositionParser;
    private final OrderManagementService orderManagementService;
    private final MarketDataBridge marketDataBridge;
    private final WebSocketHandler webSocketHandler;

    private StrategyConfig config;
    private volatile StrategyStatus status;
    private final StrategyMetrics metrics;
    private Instant startTime;

    // Per-instrument state
    private final Map<String, Strategy> ta4jStrategyMap = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Indicator<Num>>> indicatorMaps = new ConcurrentHashMap<>();
    private final Map<String, Boolean> openPositions = new ConcurrentHashMap<>();
    private final Map<String, BigDecimal> entryPrices = new ConcurrentHashMap<>();

    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> squareOffTask;

    public Ta4jStrategyEngine(StrategyDefinition definition,
                              IndicatorRegistry indicatorRegistry,
                              RuleRegistry ruleRegistry,
                              CompositionExpressionParser compositionParser,
                              OrderManagementService orderManagementService,
                              MarketDataBridge marketDataBridge,
                              WebSocketHandler webSocketHandler) {
        this.definition = definition;
        this.indicatorRegistry = indicatorRegistry;
        this.ruleRegistry = ruleRegistry;
        this.compositionParser = compositionParser;
        this.orderManagementService = orderManagementService;
        this.marketDataBridge = marketDataBridge;
        this.webSocketHandler = webSocketHandler;
        this.status = StrategyStatus.CREATED;
        this.metrics = new StrategyMetrics();
    }

    // ----------------------------------------------------------------
    // TradingStrategy interface
    // ----------------------------------------------------------------

    @Override
    public String getStrategyId() {
        return definition.strategyId();
    }

    @Override
    public String getStrategyName() {
        return definition.strategyName();
    }

    @Override
    public String getDescription() {
        return definition.description();
    }

    @Override
    public void initialize(StrategyConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("StrategyConfig cannot be null");
        }
        this.config = config;

        List<String> instruments = definition.universe();
        if (instruments == null || instruments.isEmpty()) {
            log.warn("Strategy {} initialized with empty universe", definition.strategyId());
            return;
        }

        for (String instrumentToken : instruments) {
            initializeInstrument(instrumentToken);
        }

        log.info("Initialized strategy {} for client {} with {} instruments",
                definition.strategyId(), config.getClientId(), instruments.size());
    }

    @Override
    public void start() {
        if (status == StrategyStatus.RUNNING) {
            log.warn("Strategy {} is already running", definition.strategyId());
            return;
        }
        if (config == null) {
            throw new IllegalStateException("Strategy must be initialized before starting");
        }

        status = StrategyStatus.RUNNING;
        startTime = Instant.now();

        // Auto-subscribe instruments to WebSocket feed
        subscribeWebSocketInstruments();

        Duration barPeriod = parseBarPeriod(definition.barPeriod());
        for (String instrumentToken : definition.universe()) {
            marketDataBridge.subscribe(instrumentToken, this, barPeriod);
        }

        // Schedule square-off if configured
        if (definition.riskManagement() != null && definition.riskManagement().squareOffTime() != null) {
            scheduleSquareOff(definition.riskManagement().squareOffTime());
        }

        log.info("Started strategy {} for client {}", definition.strategyId(), config.getClientId());
    }

    @Override
    public void stop() {
        if (status == StrategyStatus.STOPPED) {
            log.warn("Strategy {} is already stopped", definition.strategyId());
            return;
        }

        log.info("Stopping strategy {} for client {}", definition.strategyId(),
                config != null ? config.getClientId() : "unknown");

        status = StrategyStatus.STOPPED;

        // Unsubscribe from WebSocket feed
        unsubscribeWebSocketInstruments();

        // Unsubscribe from market data bridge
        if (definition.universe() != null) {
            for (String instrumentToken : definition.universe()) {
                marketDataBridge.unsubscribe(instrumentToken, this);
            }
        }

        // Cancel square-off scheduler
        cancelSquareOffScheduler();

        // Update uptime
        if (startTime != null) {
            metrics.setUptimeSeconds(Instant.now().getEpochSecond() - startTime.getEpochSecond());
        }

        log.info("Stopped strategy {}", definition.strategyId());
    }

    @Override
    public void pause() {
        if (status != StrategyStatus.RUNNING) {
            log.warn("Cannot pause strategy {} — current status: {}", definition.strategyId(), status);
            return;
        }
        status = StrategyStatus.PAUSED;
        log.info("Paused strategy {}", definition.strategyId());
    }

    @Override
    public void resume() {
        if (status != StrategyStatus.PAUSED) {
            log.warn("Cannot resume strategy {} — current status: {}", definition.strategyId(), status);
            return;
        }
        status = StrategyStatus.RUNNING;
        log.info("Resumed strategy {}", definition.strategyId());
    }

    @Override
    public boolean isRunning() {
        return status == StrategyStatus.RUNNING;
    }

    @Override
    public StrategyStatus getStatus() {
        return status;
    }

    @Override
    public StrategyMetrics getMetrics() {
        if (status == StrategyStatus.RUNNING && startTime != null) {
            metrics.setUptimeSeconds(Instant.now().getEpochSecond() - startTime.getEpochSecond());
        }
        return metrics;
    }

    @Override
    public void destroy() {
        if (status == StrategyStatus.RUNNING || status == StrategyStatus.PAUSED) {
            stop();
        }
        ta4jStrategyMap.clear();
        indicatorMaps.clear();
        openPositions.clear();
        entryPrices.clear();
        config = null;
        log.info("Destroyed strategy {}", definition.strategyId());
    }

    // ----------------------------------------------------------------
    // BarListener callback
    // ----------------------------------------------------------------

    @Override
    public void onBarAdded(String instrumentToken, Bar bar) {
        if (status == StrategyStatus.PAUSED) {
            // Data continues flowing but no rule evaluation
            log.debug("Strategy {} paused — skipping rule evaluation for {}", definition.strategyId(), instrumentToken);
            return;
        }

        if (status != StrategyStatus.RUNNING) {
            return;
        }

        try {
            evaluateRules(instrumentToken);
        } catch (Exception e) {
            log.error("Error evaluating rules for strategy {} instrument {}: {}",
                    definition.strategyId(), instrumentToken, e.getMessage(), e);
        }
    }

    // ----------------------------------------------------------------
    // Rule evaluation and order execution
    // ----------------------------------------------------------------

    void evaluateRules(String instrumentToken) {
        Strategy ta4jStrategy = ta4jStrategyMap.get(instrumentToken);
        BarSeries series = marketDataBridge.getBarSeries(instrumentToken);

        if (ta4jStrategy == null || series == null || series.isEmpty()) {
            return;
        }

        int endIndex = series.getEndIndex();
        boolean hasPosition = Boolean.TRUE.equals(openPositions.get(instrumentToken));

        // Check risk management (stop-loss) first if position exists
        if (hasPosition) {
            if (shouldStopLoss(instrumentToken, series, endIndex)) {
                executeExit(instrumentToken, series, endIndex);
                return;
            }
        }

        if (!hasPosition && ta4jStrategy.shouldEnter(endIndex)) {
            executeEntry(instrumentToken, series, endIndex);
        } else if (hasPosition && ta4jStrategy.shouldExit(endIndex)) {
            executeExit(instrumentToken, series, endIndex);
        }
    }

    void executeEntry(String instrumentToken, BarSeries series, int barIndex) {
        // Prevent duplicate entries
        if (Boolean.TRUE.equals(openPositions.get(instrumentToken))) {
            log.debug("Already have position for {} — skipping entry", instrumentToken);
            return;
        }

        OrderRequest request = buildOrderRequest(instrumentToken, TransactionType.BUY);
        try {
            OrderResponse response = orderManagementService.placeOrder(config.getClientId(), request);
            metrics.incrementOrdersPlaced();

            if (response != null && response.getOrderId() != null) {
                openPositions.put(instrumentToken, true);
                // Record entry price for stop-loss calculation
                BigDecimal entryPrice = BigDecimal.valueOf(series.getBar(barIndex).getClosePrice().doubleValue());
                entryPrices.put(instrumentToken, entryPrice);
                metrics.setSuccessfulOrders(metrics.getSuccessfulOrders() + 1);
                log.info("Entry BUY order placed for {} — orderId={}", instrumentToken, response.getOrderId());
            } else {
                metrics.setFailedOrders(metrics.getFailedOrders() + 1);
                log.error("Entry BUY order failed for {} — no orderId returned", instrumentToken);
            }
        } catch (Exception e) {
            metrics.incrementOrdersPlaced();
            metrics.setFailedOrders(metrics.getFailedOrders() + 1);
            log.error("Entry BUY order failed for {}: {}", instrumentToken, e.getMessage(), e);
        }
    }

    void executeExit(String instrumentToken, BarSeries series, int barIndex) {
        if (!Boolean.TRUE.equals(openPositions.get(instrumentToken))) {
            return;
        }

        OrderRequest request = buildOrderRequest(instrumentToken, TransactionType.SELL);
        try {
            OrderResponse response = orderManagementService.placeOrder(config.getClientId(), request);
            metrics.incrementOrdersPlaced();

            if (response != null && response.getOrderId() != null) {
                openPositions.put(instrumentToken, false);
                entryPrices.remove(instrumentToken);
                metrics.setSuccessfulOrders(metrics.getSuccessfulOrders() + 1);
                log.info("Exit SELL order placed for {} — orderId={}", instrumentToken, response.getOrderId());
            } else {
                metrics.setFailedOrders(metrics.getFailedOrders() + 1);
                log.error("Exit SELL order failed for {} — no orderId returned", instrumentToken);
            }
        } catch (Exception e) {
            metrics.incrementOrdersPlaced();
            metrics.setFailedOrders(metrics.getFailedOrders() + 1);
            log.error("Exit SELL order failed for {}: {}", instrumentToken, e.getMessage(), e);
        }
    }

    // ----------------------------------------------------------------
    // Risk management
    // ----------------------------------------------------------------

    private boolean shouldStopLoss(String instrumentToken, BarSeries series, int barIndex) {
        RiskManagement risk = definition.riskManagement();
        if (risk == null || risk.stopLossPercent() == null) {
            return false;
        }

        BigDecimal entryPrice = entryPrices.get(instrumentToken);
        if (entryPrice == null || entryPrice.compareTo(BigDecimal.ZERO) == 0) {
            return false;
        }

        BigDecimal currentPrice = BigDecimal.valueOf(series.getBar(barIndex).getClosePrice().doubleValue());
        BigDecimal lossPercent = entryPrice.subtract(currentPrice)
                .divide(entryPrice, 6, java.math.RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100));

        if (lossPercent.compareTo(BigDecimal.valueOf(risk.stopLossPercent())) >= 0) {
            log.info("Stop-loss triggered for {} — loss {}% >= threshold {}%",
                    instrumentToken, lossPercent, risk.stopLossPercent());
            return true;
        }
        return false;
    }

    // ----------------------------------------------------------------
    // Square-off scheduling
    // ----------------------------------------------------------------

    void scheduleSquareOff(String squareOffTimeStr) {
        if (squareOffTimeStr == null || squareOffTimeStr.isBlank()) {
            return;
        }

        try {
            LocalTime squareOffTime = LocalTime.parse(squareOffTimeStr);
            ZonedDateTime now = ZonedDateTime.now(IST);
            ZonedDateTime squareOffDateTime = now.with(squareOffTime);

            if (squareOffDateTime.isBefore(now)) {
                // Already past today's square-off time
                log.warn("Square-off time {} has already passed for today", squareOffTimeStr);
                return;
            }

            long delayMillis = java.time.Duration.between(now, squareOffDateTime).toMillis();

            if (scheduler == null) {
                scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                    Thread t = new Thread(r, "squareoff-" + definition.strategyId());
                    t.setDaemon(true);
                    return t;
                });
            }

            squareOffTask = scheduler.schedule(this::squareOffAllPositions, delayMillis, TimeUnit.MILLISECONDS);
            log.info("Scheduled square-off at {} for strategy {}", squareOffTimeStr, definition.strategyId());

        } catch (Exception e) {
            log.error("Failed to schedule square-off for {}: {}", definition.strategyId(), e.getMessage(), e);
        }
    }

    void squareOffAllPositions() {
        log.info("Executing square-off for strategy {}", definition.strategyId());

        for (String instrumentToken : definition.universe()) {
            if (Boolean.TRUE.equals(openPositions.get(instrumentToken))) {
                BarSeries series = marketDataBridge.getBarSeries(instrumentToken);
                int endIndex = series != null && !series.isEmpty() ? series.getEndIndex() : -1;
                executeExit(instrumentToken, series, endIndex);
            }
        }
    }

    private void cancelSquareOffScheduler() {
        if (squareOffTask != null) {
            squareOffTask.cancel(false);
            squareOffTask = null;
        }
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    // ----------------------------------------------------------------
    // WebSocket subscription management
    // ----------------------------------------------------------------

    private static final int WS_CONNECT_WAIT_MS = 5000;
    private static final int WS_CONNECT_POLL_MS = 100;

    private void subscribeWebSocketInstruments() {
        if (definition.universe() == null || definition.universe().isEmpty()) {
            return;
        }

        try {
            String clientId = config.getClientId();
            if (!webSocketHandler.isConnected(clientId)) {
                webSocketHandler.connect(clientId);
                // Wait for async connection to establish
                if (!waitForConnection(clientId)) {
                    log.warn("WebSocket connection timeout for client {} — instruments not subscribed for strategy {}",
                            clientId, definition.strategyId());
                    return;
                }
            }

            SubscriptionMode mode = determineSubscriptionMode();
            String exchangeSegment = definition.orderConfig().exchangeSegment();

            for (String instrumentToken : definition.universe()) {
                webSocketHandler.subscribe(clientId,
                        new SubscriptionRequest(instrumentToken, mode, exchangeSegment));
            }

            log.info("Subscribed {} instruments to WebSocket in {} mode for strategy {}",
                    definition.universe().size(), mode, definition.strategyId());
        } catch (Exception e) {
            log.error("Failed to subscribe WebSocket instruments for strategy {}: {}",
                    definition.strategyId(), e.getMessage(), e);
        }
    }

    private boolean waitForConnection(String clientId) {
        long deadline = System.currentTimeMillis() + WS_CONNECT_WAIT_MS;
        while (System.currentTimeMillis() < deadline) {
            if (webSocketHandler.isConnected(clientId)) {
                return true;
            }
            try {
                Thread.sleep(WS_CONNECT_POLL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    private void unsubscribeWebSocketInstruments() {
        if (config == null) {
            return;
        }

        try {
            String clientId = config.getClientId();
            if (webSocketHandler.isConnected(clientId)) {
                webSocketHandler.disconnect(clientId);
                log.info("Disconnected WebSocket for strategy {}", definition.strategyId());
            }
        } catch (Exception e) {
            log.error("Failed to disconnect WebSocket for strategy {}: {}",
                    definition.strategyId(), e.getMessage(), e);
        }
    }

    /**
     * Determines the WebSocket subscription mode based on indicator types.
     * If any indicator requires order book depth data (ORDER_BOOK_IMBALANCE, BID_ASK_SPREAD),
     * returns DEPTH_20. Otherwise returns TICKER (sufficient for all standard OHLCV indicators).
     */
    SubscriptionMode determineSubscriptionMode() {
        if (definition.indicators() != null) {
            for (IndicatorDefinition ind : definition.indicators()) {
                if (DEPTH_INDICATOR_TYPES.contains(ind.type())) {
                    return SubscriptionMode.DEPTH_20;
                }
            }
        }
        return SubscriptionMode.TICKER;
    }

    // ----------------------------------------------------------------
    // Instrument initialization
    // ----------------------------------------------------------------

    private void initializeInstrument(String instrumentToken) {
        BarSeries series = marketDataBridge.getBarSeries(instrumentToken);
        if (series == null) {
            // Series will be created when MarketDataBridge.subscribe() is called on start()
            // For now, create a temporary series for indicator instantiation
            series = new org.ta4j.core.BaseBarSeriesBuilder()
                    .withName("init-" + instrumentToken)
                    .build();
        }

        // 1. Instantiate all indicators in dependency order
        Map<String, Indicator<Num>> resolvedIndicators = instantiateIndicators(series);
        indicatorMaps.put(instrumentToken, resolvedIndicators);

        // 2. Build entry and exit rules
        Map<String, Rule> entryRuleMap = instantiateRules(definition.entryRules(), resolvedIndicators);
        Map<String, Rule> exitRuleMap = instantiateRules(definition.exitRules(), resolvedIndicators);

        // 3. Compose entry and exit rules using composition expressions
        Rule composedEntry = compositionParser.parse(definition.entryComposition(), entryRuleMap);
        Rule composedExit = compositionParser.parse(definition.exitComposition(), exitRuleMap);

        // 4. Build ta4j Strategy
        Strategy ta4jStrategy = new BaseStrategy(
                definition.strategyId() + "-" + instrumentToken,
                composedEntry,
                composedExit);
        ta4jStrategyMap.put(instrumentToken, ta4jStrategy);

        openPositions.put(instrumentToken, false);

        log.debug("Initialized instrument {} for strategy {} with {} indicators, {} entry rules, {} exit rules",
                instrumentToken, definition.strategyId(),
                definition.indicators().size(),
                definition.entryRules().size(),
                definition.exitRules().size());
    }

    private Map<String, Indicator<Num>> instantiateIndicators(BarSeries series) {
        Map<String, Indicator<Num>> resolved = new HashMap<>();

        // Add built-in price source indicators
        resolved.put("CLOSE", new ClosePriceIndicator(series));
        resolved.put("OPEN", new org.ta4j.core.indicators.helpers.OpenPriceIndicator(series));
        resolved.put("HIGH", new org.ta4j.core.indicators.helpers.HighPriceIndicator(series));
        resolved.put("LOW", new org.ta4j.core.indicators.helpers.LowPriceIndicator(series));
        resolved.put("VOLUME", new org.ta4j.core.indicators.helpers.VolumeIndicator(series));

        // Instantiate user-defined indicators (topological order assumed valid after validation)
        if (definition.indicators() != null) {
            for (IndicatorDefinition indDef : definition.indicators()) {
                Map<String, Object> params = indDef.params() != null ? new HashMap<>(indDef.params()) : new HashMap<>();

                // If source is specified and refers to another indicator, add it to resolved map
                if (indDef.source() != null && !indDef.source().isBlank()) {
                    Indicator<Num> sourceIndicator = resolved.get(indDef.source());
                    if (sourceIndicator != null) {
                        params.put("source", indDef.source());
                    }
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
    // Order building
    // ----------------------------------------------------------------

    private OrderRequest buildOrderRequest(String instrumentToken, TransactionType txnType) {
        OrderConfig oc = definition.orderConfig();

        OrderRequest request = new OrderRequest();
        request.setClientId(config.getClientId());
        request.setSecurityId(instrumentToken);
        request.setExchangeSegment(oc.exchangeSegment());
        request.setTransactionType(txnType);
        request.setOrderType(parseOrderType(oc.orderType()));
        request.setProductType(parseProductType(oc.productType()));
        request.setQuantity(oc.quantity());
        request.setValidity("DAY");

        if (parseOrderType(oc.orderType()) == OrderType.MARKET) {
            request.setPrice(BigDecimal.ZERO);
        }

        return request;
    }

    private OrderType parseOrderType(String orderTypeStr) {
        try {
            return OrderType.valueOf(orderTypeStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            log.warn("Invalid order type '{}', defaulting to MARKET", orderTypeStr);
            return OrderType.MARKET;
        }
    }

    private ProductType parseProductType(String productTypeStr) {
        try {
            return ProductType.valueOf(productTypeStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            log.warn("Invalid product type '{}', defaulting to INTRADAY", productTypeStr);
            return ProductType.INTRADAY;
        }
    }

    // ----------------------------------------------------------------
    // Bar period parsing
    // ----------------------------------------------------------------

    static Duration parseBarPeriod(String barPeriod) {
        if (barPeriod == null || barPeriod.isBlank()) {
            return Duration.ofMinutes(1); // default
        }
        String lower = barPeriod.trim().toLowerCase();
        if (lower.endsWith("s")) {
            return Duration.ofSeconds(Long.parseLong(lower.substring(0, lower.length() - 1)));
        } else if (lower.endsWith("m")) {
            return Duration.ofMinutes(Long.parseLong(lower.substring(0, lower.length() - 1)));
        }
        return Duration.ofMinutes(1);
    }

    // ----------------------------------------------------------------
    // Accessors for testing
    // ----------------------------------------------------------------

    StrategyDefinition getDefinition() {
        return definition;
    }

    Map<String, Boolean> getOpenPositions() {
        return openPositions;
    }

    Map<String, BigDecimal> getEntryPrices() {
        return entryPrices;
    }

    StrategyConfig getConfig() {
        return config;
    }
}
