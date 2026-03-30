package vpg.cloudtrading.dhan.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import vpg.cloudtrading.dhan.service.OrderManagementService;

/**
 * Unit tests for the enhanced StrategyRegistry supporting both
 * class-based and instance-based strategy registration.
 */
class StrategyRegistryTest {

    private StrategyRegistry registry;
    private OrderManagementService oms;

    @BeforeEach
    void setUp() {
        oms = mock(OrderManagementService.class);
        registry = new StrategyRegistry(oms);
    }

    // --- Instance-based registration and lookup ---

    @Test
    void registerStrategyInstance_addsToRegistry() {
        TradingStrategy mockStrategy = createMockStrategy("test-strategy", "Test Strategy", "A test");
        registry.registerStrategyInstance("test-strategy", mockStrategy);

        assertTrue(registry.isRegistered("test-strategy"));
        assertEquals(1, registry.getStrategyCount());
    }

    @Test
    void registerStrategyInstance_rejectsNullId() {
        TradingStrategy mockStrategy = createMockStrategy("x", "X", "X");
        assertThrows(IllegalArgumentException.class,
                () -> registry.registerStrategyInstance(null, mockStrategy));
    }

    @Test
    void registerStrategyInstance_rejectsEmptyId() {
        TradingStrategy mockStrategy = createMockStrategy("x", "X", "X");
        assertThrows(IllegalArgumentException.class,
                () -> registry.registerStrategyInstance("  ", mockStrategy));
    }

    @Test
    void createStrategy_returnsInstanceBasedStrategy() {
        TradingStrategy mockStrategy = createMockStrategy("inst-1", "Instance One", "Desc");
        registry.registerStrategyInstance("inst-1", mockStrategy);

        TradingStrategy result = registry.createStrategy("inst-1");
        assertSame(mockStrategy, result);
    }

    @Test
    void unregisterStrategyInstance_removesStrategy() {
        TradingStrategy mockStrategy = createMockStrategy("to-remove", "Remove Me", "Desc");
        registry.registerStrategyInstance("to-remove", mockStrategy);
        assertTrue(registry.isRegistered("to-remove"));

        registry.unregisterStrategyInstance("to-remove");
        assertFalse(registry.isRegistered("to-remove"));
    }

    @Test
    void unregisterStrategyInstance_noOpForUnknownId() {
        // Should not throw
        registry.unregisterStrategyInstance("nonexistent");
        assertFalse(registry.isRegistered("nonexistent"));
    }

    @Test
    void getAllStrategyInstances_returnsRegisteredInstances() {
        TradingStrategy s1 = createMockStrategy("a", "A", "A");
        TradingStrategy s2 = createMockStrategy("b", "B", "B");
        registry.registerStrategyInstance("a", s1);
        registry.registerStrategyInstance("b", s2);

        var instances = registry.getAllStrategyInstances();
        assertEquals(2, instances.size());
        assertSame(s1, instances.get("a"));
        assertSame(s2, instances.get("b"));
    }

    // --- Class-based registration ---

    @Test
    void registerStrategy_classBased_addsToRegistry() {
        registry.registerStrategy(BuyAndHoldStrategy.class);
        assertTrue(registry.isRegistered("buy-and-hold"));
    }

    @Test
    void createStrategy_classBased_returnsNewInstance() {
        registry.registerStrategy(BuyAndHoldStrategy.class);
        TradingStrategy result = registry.createStrategy("buy-and-hold");
        assertNotNull(result);
        assertEquals("buy-and-hold", result.getStrategyId());
    }

    // --- Instance-based takes priority over class-based ---

    @Test
    void createStrategy_instanceTakesPriorityOverClass() {
        // Register class-based first
        registry.registerStrategy(BuyAndHoldStrategy.class);

        // Override with instance-based using same ID
        TradingStrategy override = createMockStrategy("buy-and-hold", "Override", "Override desc");
        registry.registerStrategyInstance("buy-and-hold", override);

        TradingStrategy result = registry.createStrategy("buy-and-hold");
        assertSame(override, result, "Instance-based should take priority over class-based");
    }

    // --- Mixed class-based and instance-based coexistence ---

    @Test
    void mixedStrategies_coexist() {
        registry.registerStrategy(BuyAndHoldStrategy.class);
        TradingStrategy ta4jStrategy = createMockStrategy("vwap-reversion", "VWAP Reversion", "JSON-defined");
        registry.registerStrategyInstance("vwap-reversion", ta4jStrategy);

        assertTrue(registry.isRegistered("buy-and-hold"));
        assertTrue(registry.isRegistered("vwap-reversion"));
        assertEquals(2, registry.getStrategyCount());

        // Class-based returns new instance
        TradingStrategy bah = registry.createStrategy("buy-and-hold");
        assertEquals("buy-and-hold", bah.getStrategyId());

        // Instance-based returns same object
        TradingStrategy vwap = registry.createStrategy("vwap-reversion");
        assertSame(ta4jStrategy, vwap);
    }

    @Test
    void getAllStrategies_returnsOnlyClassBased() {
        registry.registerStrategy(BuyAndHoldStrategy.class);
        registry.registerStrategyInstance("inst-1", createMockStrategy("inst-1", "I", "I"));

        var classBased = registry.getAllStrategies();
        assertEquals(1, classBased.size());
        assertTrue(classBased.containsKey("buy-and-hold"));
        assertFalse(classBased.containsKey("inst-1"));
    }

    @Test
    void getAllStrategyInstances_returnsOnlyInstanceBased() {
        registry.registerStrategy(BuyAndHoldStrategy.class);
        TradingStrategy inst = createMockStrategy("inst-1", "I", "I");
        registry.registerStrategyInstance("inst-1", inst);

        var instances = registry.getAllStrategyInstances();
        assertEquals(1, instances.size());
        assertTrue(instances.containsKey("inst-1"));
        assertFalse(instances.containsKey("buy-and-hold"));
    }

    @Test
    void createStrategy_throwsForUnknownId() {
        assertThrows(IllegalArgumentException.class,
                () -> registry.createStrategy("nonexistent"));
    }

    @Test
    void unregisterStrategy_removesBothClassAndInstance() {
        registry.registerStrategy(BuyAndHoldStrategy.class);
        registry.registerStrategyInstance("buy-and-hold", createMockStrategy("buy-and-hold", "X", "X"));

        assertTrue(registry.unregisterStrategy("buy-and-hold"));
        assertFalse(registry.isRegistered("buy-and-hold"));
        assertEquals(0, registry.getStrategyCount());
    }

    // --- Helper ---

    private TradingStrategy createMockStrategy(String id, String name, String description) {
        TradingStrategy mock = mock(TradingStrategy.class);
        when(mock.getStrategyId()).thenReturn(id);
        when(mock.getStrategyName()).thenReturn(name);
        when(mock.getDescription()).thenReturn(description);
        return mock;
    }
}
