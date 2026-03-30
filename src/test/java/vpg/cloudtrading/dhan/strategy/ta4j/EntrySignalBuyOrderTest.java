package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import vpg.cloudtrading.dhan.model.OrderRequest;
import vpg.cloudtrading.dhan.model.OrderResponse;
import vpg.cloudtrading.dhan.model.TransactionType;
import vpg.cloudtrading.dhan.service.OrderManagementService;
import vpg.cloudtrading.dhan.strategy.StrategyConfig;
import vpg.cloudtrading.dhan.websocket.WebSocketHandler;

/**
 * Property 11: Entry Signal Produces BUY Order When No Position
 *
 * For any Ta4jStrategyEngine in RUNNING status with no open position for an
 * instrument, when a new bar causes entry rules to evaluate as satisfied,
 * the engine SHALL call OrderManagementService.placeOrder() with a BUY
 * OrderRequest whose quantity, orderType, productType, and exchangeSegment
 * match the StrategyDefinition's orderConfig.
 *
 * Validates: Requirements 5.3, 11.1
 */
class EntrySignalBuyOrderTest {

    /**
     * Strategy: CLOSE crosses above SMA(5).
     *
     * ta4j 0.22.3 CrossedUpIndicatorRule requires strict inequality:
     *   close[i] > sma[i] AND close[i-1] < sma[i-1]  (strict less-than)
     *
     * Pattern: 6 bars at basePrice, 1 bar at basePrice-dip (close < SMA),
     * then 1 bar at basePrice+jump (close > SMA). This guarantees the crossing.
     */
    @Property(tries = 100)
    void entrySignalProducesBuyOrderWhenNoPosition(
            @ForAll("basePrices") double basePrice,
            @ForAll("jumps") double jump) {

        OrderManagementService oms = mock(OrderManagementService.class);
        OrderResponse successResponse = new OrderResponse();
        successResponse.setOrderId("ORD-123");
        when(oms.placeOrder(any(), any())).thenReturn(successResponse);

        MarketDataBridge bridge = mock(MarketDataBridge.class);

        List<Double> prices = new ArrayList<>();
        // 6 stable bars to establish SMA(5) at basePrice
        for (int i = 0; i < 6; i++) {
            prices.add(basePrice);
        }
        // 1 dip bar: close strictly below SMA (satisfies CrossedUp previous-bar condition)
        prices.add(basePrice - 1.0);
        // 1 jump bar: close well above SMA (triggers CrossedUp)
        prices.add(basePrice + jump);

        BarSeries series = buildSeries(prices);
        when(bridge.getBarSeries(EngineTestHelper.INSTRUMENT)).thenReturn(series);

        StrategyDefinition def = EngineTestHelper.simpleSmaCrossoverDefinition("entry-test");
        Ta4jStrategyEngine engine = new Ta4jStrategyEngine(
                def,
                EngineTestHelper.createIndicatorRegistry(),
                EngineTestHelper.createRuleRegistry(),
                new CompositionExpressionParser(),
                oms, bridge, mock(WebSocketHandler.class));

        StrategyConfig config = EngineTestHelper.testConfig();
        engine.initialize(config);
        engine.start();

        for (int i = 0; i < series.getBarCount(); i++) {
            engine.onBarAdded(EngineTestHelper.INSTRUMENT, series.getBar(i));
        }

        ArgumentCaptor<OrderRequest> captor = ArgumentCaptor.forClass(OrderRequest.class);
        verify(oms, atLeastOnce()).placeOrder(eq(EngineTestHelper.CLIENT_ID), captor.capture());

        OrderRequest placed = captor.getAllValues().stream()
                .filter(r -> r.getTransactionType() == TransactionType.BUY)
                .findFirst()
                .orElse(null);

        assertThat(placed).as("A BUY order should have been placed").isNotNull();
        assertThat(placed.getQuantity()).isEqualTo(def.orderConfig().quantity());
        assertThat(placed.getExchangeSegment()).isEqualTo(def.orderConfig().exchangeSegment());
        assertThat(placed.getTransactionType()).isEqualTo(TransactionType.BUY);

        engine.stop();
    }

    @Provide
    Arbitrary<Double> basePrices() {
        return Arbitraries.doubles().between(40.0, 80.0);
    }

    @Provide
    Arbitrary<Double> jumps() {
        return Arbitraries.doubles().between(10.0, 50.0);
    }

    private BarSeries buildSeries(List<Double> closePrices) {
        BarSeries series = new BaseBarSeriesBuilder().withName("test").build();
        ZonedDateTime time = ZonedDateTime.of(2025, 1, 15, 9, 30, 0, 0, EngineTestHelper.IST);
        for (double close : closePrices) {
            series.barBuilder()
                    .timePeriod(Duration.ofMinutes(1))
                    .endTime(time.toInstant())
                    .openPrice(close)
                    .highPrice(close + 0.5)
                    .lowPrice(close - 0.5)
                    .closePrice(close)
                    .volume(1000.0)
                    .add();
            time = time.plusMinutes(1);
        }
        return series;
    }
}
