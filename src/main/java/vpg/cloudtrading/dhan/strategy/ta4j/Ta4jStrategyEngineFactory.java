package vpg.cloudtrading.dhan.strategy.ta4j;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import vpg.cloudtrading.dhan.service.OrderManagementService;
import vpg.cloudtrading.dhan.websocket.WebSocketHandler;

/**
 * Factory for creating {@link Ta4jStrategyEngine} instances from
 * {@link StrategyDefinition} objects. Injects all required dependencies
 * so that each engine instance is fully wired.
 */
@Component
public class Ta4jStrategyEngineFactory {

    private static final Logger log = LoggerFactory.getLogger(Ta4jStrategyEngineFactory.class);

    private final IndicatorRegistry indicatorRegistry;
    private final RuleRegistry ruleRegistry;
    private final CompositionExpressionParser compositionParser;
    private final OrderManagementService orderManagementService;
    private final MarketDataBridge marketDataBridge;
    private final WebSocketHandler webSocketHandler;

    public Ta4jStrategyEngineFactory(IndicatorRegistry indicatorRegistry,
                                     RuleRegistry ruleRegistry,
                                     CompositionExpressionParser compositionParser,
                                     OrderManagementService orderManagementService,
                                     MarketDataBridge marketDataBridge,
                                     WebSocketHandler webSocketHandler) {
        this.indicatorRegistry = indicatorRegistry;
        this.ruleRegistry = ruleRegistry;
        this.compositionParser = compositionParser;
        this.orderManagementService = orderManagementService;
        this.marketDataBridge = marketDataBridge;
        this.webSocketHandler = webSocketHandler;
    }

    /**
     * Creates a new {@link Ta4jStrategyEngine} configured with the given definition.
     *
     * @param definition the strategy definition to build the engine from
     * @return a fully wired engine instance (not yet initialized or started)
     */
    public Ta4jStrategyEngine create(StrategyDefinition definition) {
        if (definition == null) {
            throw new IllegalArgumentException("StrategyDefinition cannot be null");
        }

        log.info("Creating Ta4jStrategyEngine for strategy: {}", definition.strategyId());

        return new Ta4jStrategyEngine(
                definition,
                indicatorRegistry,
                ruleRegistry,
                compositionParser,
                orderManagementService,
                marketDataBridge,
                webSocketHandler);
    }
}
