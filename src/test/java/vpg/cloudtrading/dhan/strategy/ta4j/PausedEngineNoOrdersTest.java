package vpg.cloudtrading.dhan.strategy.ta4j;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import vpg.cloudtrading.dhan.model.OrderResponse;
import vpg.cloudtrading.dhan.service.OrderManagementService;
import vpg.cloudtrading.dhan.websocket.WebSocketHandler;

/**
 * Property 14: Paused Engine Does Not Place Orders
 *
 * For any Ta4jStrategyEngine in PAUSED status, regardless of bar data received
 * and rule evaluation outcomes, the engine SHALL NOT call
 * OrderManagementService.placeOrder().
 *
 * Validates: Requirements 5.5
 */
class PausedEngineNoOrdersTest {

    @Property(tries = 100)
    void pausedEngineNeverPlacesOrders(@ForAll("anyPriceSeries") List<Double> prices) {
        OrderManagementService oms = mock(OrderManagementService.class);
        OrderResponse successResponse = new OrderResponse();
        successResponse.setOrderId("ORD-PAUSED");
        when(oms.placeOrder(any(), any())).thenReturn(successResponse);

        MarketDataBridge bridge = mock(MarketDataBridge.class);
        BarSeries series = buildSeries(prices);
        when(bridge.getBarSeries(EngineTestHelper.INSTRUMENT)).thenReturn(series);

        StrategyDefinition def = EngineTestHelper.simpleSmaCrossoverDefinition("paused-test");
        Ta4jStrategyEngine engine = new Ta4jStrategyEngine(
                def,
                EngineTestHelper.createIndicatorRegistry(),
                EngineTestHelper.createRuleRegistry(),
                new CompositionExpressionParser(),
                oms, bridge, mock(WebSocketHandler.class));

        engine.initialize(EngineTestHelper.testConfig());
        engine.start();
        engine.pause();

        // Feed all bars while paused
        for (int i = 0; i < series.getBarCount(); i++) {
            engine.onBarAdded(EngineTestHelper.INSTRUMENT, series.getBar(i));
        }

        // No orders should have been placed while paused
        verify(oms, never()).placeOrder(any(), any());

        engine.stop();
    }

    @Provide
    Arbitrary<List<Double>> anyPriceSeries() {
        // Generate varied price sequences that would normally trigger entry/exit
        return Arbitraries.doubles().between(10.0, 200.0)
                .list().ofMinSize(6).ofMaxSize(20);
    }

    private BarSeries buildSeries(List<Double> closePrices) {
        BarSeries series = new BaseBarSeriesBuilder().withName("test").build();
        ZonedDateTime time = ZonedDateTime.of(2025, 1, 15, 9, 30, 0, 0, EngineTestHelper.IST);
        for (double close : closePrices) {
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
    }
}
