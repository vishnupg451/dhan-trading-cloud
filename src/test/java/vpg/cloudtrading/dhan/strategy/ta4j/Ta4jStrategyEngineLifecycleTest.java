package vpg.cloudtrading.dhan.strategy.ta4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;

import vpg.cloudtrading.dhan.model.OrderResponse;
import vpg.cloudtrading.dhan.service.OrderManagementService;
import vpg.cloudtrading.dhan.strategy.StrategyConfig;
import vpg.cloudtrading.dhan.strategy.StrategyStatus;
import vpg.cloudtrading.dhan.websocket.WebSocketHandler;

/**
 * Unit tests for Ta4jStrategyEngine lifecycle state transitions.
 *
 * Tests: CREATED→RUNNING→PAUSED→RUNNING→STOPPED transitions
 * Tests: Invalid transitions are handled gracefully
 * Tests: Engine properties (id, name, description, metrics)
 *
 * Validates: Requirements 5.1, 5.5, 5.6, 5.8
 */
class Ta4jStrategyEngineLifecycleTest {

    private OrderManagementService oms;
    private MarketDataBridge bridge;
    private Ta4jStrategyEngine engine;
    private StrategyDefinition def;

    @BeforeEach
    void setUp() {
        oms = mock(OrderManagementService.class);
        OrderResponse resp = new OrderResponse();
        resp.setOrderId("ORD-1");
        when(oms.placeOrder(any(), any())).thenReturn(resp);

        bridge = mock(MarketDataBridge.class);
        BarSeries series = new BaseBarSeriesBuilder().withName("test").build();
        when(bridge.getBarSeries(EngineTestHelper.INSTRUMENT)).thenReturn(series);

        def = EngineTestHelper.simpleSmaCrossoverDefinition("lifecycle-test");
        engine = new Ta4jStrategyEngine(
                def,
                EngineTestHelper.createIndicatorRegistry(),
                EngineTestHelper.createRuleRegistry(),
                new CompositionExpressionParser(),
                oms, bridge, mock(WebSocketHandler.class));
    }

    @Test
    void initialStatusIsCreated() {
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.CREATED);
        assertThat(engine.isRunning()).isFalse();
    }

    @Test
    void getStrategyIdReturnsDefinitionId() {
        assertThat(engine.getStrategyId()).isEqualTo("lifecycle-test");
    }

    @Test
    void getStrategyNameReturnsDefinitionName() {
        assertThat(engine.getStrategyName()).isEqualTo("Test SMA Crossover");
    }

    @Test
    void getDescriptionReturnsDefinitionDescription() {
        assertThat(engine.getDescription()).isEqualTo("Test strategy");
    }

    @Test
    void initializeSetsConfig() {
        StrategyConfig config = EngineTestHelper.testConfig();
        engine.initialize(config);
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.CREATED);
    }

    @Test
    void initializeWithNullConfigThrows() {
        assertThatThrownBy(() -> engine.initialize(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void startWithoutInitializeThrows() {
        assertThatThrownBy(() -> engine.start())
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void startTransitionsToRunning() {
        engine.initialize(EngineTestHelper.testConfig());
        engine.start();
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.RUNNING);
        assertThat(engine.isRunning()).isTrue();
    }

    @Test
    void pauseTransitionsToPaused() {
        engine.initialize(EngineTestHelper.testConfig());
        engine.start();
        engine.pause();
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.PAUSED);
        assertThat(engine.isRunning()).isFalse();
    }

    @Test
    void resumeTransitionsBackToRunning() {
        engine.initialize(EngineTestHelper.testConfig());
        engine.start();
        engine.pause();
        engine.resume();
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.RUNNING);
        assertThat(engine.isRunning()).isTrue();
    }

    @Test
    void stopFromRunningTransitionsToStopped() {
        engine.initialize(EngineTestHelper.testConfig());
        engine.start();
        engine.stop();
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.STOPPED);
        assertThat(engine.isRunning()).isFalse();
    }

    @Test
    void stopFromPausedTransitionsToStopped() {
        engine.initialize(EngineTestHelper.testConfig());
        engine.start();
        engine.pause();
        engine.stop();
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.STOPPED);
    }

    @Test
    void doubleStartIsIgnored() {
        engine.initialize(EngineTestHelper.testConfig());
        engine.start();
        engine.start(); // should not throw
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.RUNNING);
    }

    @Test
    void doubleStopIsIgnored() {
        engine.initialize(EngineTestHelper.testConfig());
        engine.start();
        engine.stop();
        engine.stop(); // should not throw
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.STOPPED);
    }

    @Test
    void pauseWhenNotRunningIsIgnored() {
        engine.initialize(EngineTestHelper.testConfig());
        engine.pause(); // not running — should be ignored
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.CREATED);
    }

    @Test
    void resumeWhenNotPausedIsIgnored() {
        engine.initialize(EngineTestHelper.testConfig());
        engine.start();
        engine.resume(); // already running — should be ignored
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.RUNNING);
    }

    @Test
    void destroyStopsRunningEngine() {
        engine.initialize(EngineTestHelper.testConfig());
        engine.start();
        engine.destroy();
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.STOPPED);
    }

    @Test
    void metricsInitiallyZero() {
        var metrics = engine.getMetrics();
        assertThat(metrics.getTotalOrders()).isZero();
        assertThat(metrics.getSuccessfulOrders()).isZero();
        assertThat(metrics.getFailedOrders()).isZero();
    }

    @Test
    void fullLifecycleTransition() {
        // CREATED → RUNNING → PAUSED → RUNNING → STOPPED
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.CREATED);

        engine.initialize(EngineTestHelper.testConfig());
        engine.start();
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.RUNNING);

        engine.pause();
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.PAUSED);

        engine.resume();
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.RUNNING);

        engine.stop();
        assertThat(engine.getStatus()).isEqualTo(StrategyStatus.STOPPED);
    }
}
