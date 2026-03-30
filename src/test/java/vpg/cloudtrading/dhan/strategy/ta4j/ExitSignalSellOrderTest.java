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
 * Property 12: Exit Signal Produces SELL Order When Position Exists
 *
 * For any Ta4jStrategyEngine in RUNNING status with an open position for an
 * instrument, when a new bar causes exit rules to evaluate as satisfied,
 * the engine SHALL call OrderManagementService.placeOrder() with a SELL
 * OrderRequest to close the position.
 *
 * Validates: Requirements 5.4, 11.3
 */
class ExitSignalSellOrderTest {

    /**
     * Strategy: CLOSE crosses above SMA(5) for entry, CLOSE crosses below SMA(5) for exit.
     *
     * Bars are added incrementally so the entry crossing is detected at its
     * actual bar index, opening a position. Then the price drops to trigger
     * the exit crossing, producing a SELL order.
     *
     * Price pattern:
     *   6x basePrice (establish SMA), 1x dip (basePrice-1), 1x jump (entry),
     *   2x highPrice (hold), 1x dropPrice (exit trigger)
     */
    @Property(tries = 100)
    void exitSignalProducesSellOrderWhenPositionExists(
            @ForAll("basePrices") double basePrice,
            @ForAll("jumps") double jump) {


        OrderManagementService oms = mock(OrderManagementService.class);
        OrderResponse successResponse = new OrderResponse();
        successResponse.setOrderId("ORD-EXIT");
        when(oms.placeOrder(any(), any())).thenReturn(successResponse);

        MarketDataBridge bridge = mock(MarketDataBridge.class);

        BarSeries series = new BaseBarSeriesBuilder().withName("test").build();
        when(bridge.getBarSeries(EngineTestHelper.INSTRUMENT)).thenReturn(series);

        double highPrice = basePrice + jump;
        // Drop well below SMA to trigger CrossedDown exit
        double dropPrice = basePrice - jump;

        List<Double> prices = new ArrayList<>();
        // 6 stable bars to establish SMA(5) at basePrice
        for (int i = 0; i < 6; i++) {
            prices.add(basePrice);
        }
        // Dip bar: close strictly below SMA (satisfies CrossedUp previous-bar condition)
        prices.add(basePrice - 1.0);
        // Jump bar: triggers entry (CrossedUp)
        prices.add(highPrice);
        // 2 bars at highPrice to shift SMA upward
        prices.add(highPrice);
        prices.add(highPrice);
        // Drop bar: close well below SMA (triggers CrossedDown exit)
        prices.add(dropPrice);

        StrategyDefinition def = EngineTestHelper.simpleSmaCrossoverDefinition("exit-test");
        Ta4jStrategyEngine engine = new Ta4jStrategyEngine(
                def,
                EngineTestHelper.createIndicatorRegistry(),
                EngineTestHelper.createRuleRegistry(),
                new CompositionExpressionParser(),
                oms, bridge, mock(WebSocketHandler.class));

        StrategyConfig config = EngineTestHelper.testConfig();
        engine.initialize(config);
        engine.start();

        // Add bars incrementally
        ZonedDateTime time = ZonedDateTime.of(2025, 1, 15, 9, 30, 0, 0, EngineTestHelper.IST);
        for (double close : prices) {
            series.barBuilder()
                    .timePeriod(Duration.ofMinutes(1))
                    .endTime(time.toInstant())
                    .openPrice(close)
                    .highPrice(close + 0.5)
                    .lowPrice(close - 0.5)
                    .closePrice(close)
                    .volume(1000.0)
                    .add();
            engine.onBarAdded(EngineTestHelper.INSTRUMENT, series.getLastBar());
            time = time.plusMinutes(1);
        }

        ArgumentCaptor<OrderRequest> captor = ArgumentCaptor.forClass(OrderRequest.class);
        verify(oms, atLeastOnce()).placeOrder(eq(EngineTestHelper.CLIENT_ID), captor.capture());

        boolean hasSell = captor.getAllValues().stream()
                .anyMatch(r -> r.getTransactionType() == TransactionType.SELL);

        assertThat(hasSell)
                .as("A SELL order should have been placed when exit signal triggers")
                .isTrue();

        engine.stop();
    }

    @Provide
    Arbitrary<Double> basePrices() {
        return Arbitraries.doubles().between(50.0, 80.0);
    }

    @Provide
    Arbitrary<Double> jumps() {
        return Arbitraries.doubles().between(15.0, 40.0);
    }
}
