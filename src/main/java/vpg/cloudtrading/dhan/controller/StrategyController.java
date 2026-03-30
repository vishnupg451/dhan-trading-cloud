package vpg.cloudtrading.dhan.controller;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vpg.cloudtrading.dhan.config.StrategyLimitProperties;
import vpg.cloudtrading.dhan.strategy.StrategyAssignment;
import vpg.cloudtrading.dhan.strategy.StrategyAssignmentStore;
import vpg.cloudtrading.dhan.strategy.StrategyConfig;
import vpg.cloudtrading.dhan.strategy.StrategyMetrics;
import vpg.cloudtrading.dhan.strategy.StrategyRegistry;
import vpg.cloudtrading.dhan.strategy.StrategyStatus;
import vpg.cloudtrading.dhan.strategy.TradingStrategy;

/**
 * REST controller for managing trading strategies.
 * Supports multiple strategies per client with independent lifecycles.
 */
@RestController
@RequestMapping("/api/strategies")
public class StrategyController {

    private static final Logger logger = LoggerFactory.getLogger(StrategyController.class);

    private final StrategyRegistry strategyRegistry;
    private final StrategyAssignmentStore assignmentStore;
    private final StrategyLimitProperties strategyLimitProperties;

    /**
     * Nested map: outer key = clientId, inner key = strategyId.
     * Thread-safe for concurrent access.
     */
    private final Map<String, Map<String, TradingStrategy>> activeStrategies = new ConcurrentHashMap<>();

    /**
     * Tracks the instrument universe for each client+strategy combination.
     * Needed because TradingStrategy interface doesn't expose its config.
     */
    private final Map<String, Map<String, List<String>>> strategyUniverses = new ConcurrentHashMap<>();

    public StrategyController(StrategyRegistry strategyRegistry,
                              StrategyAssignmentStore assignmentStore,
                              StrategyLimitProperties strategyLimitProperties) {
        this.strategyRegistry = strategyRegistry;
        this.assignmentStore = assignmentStore;
        this.strategyLimitProperties = strategyLimitProperties;
    }

    /**
     * Get all available strategies.
     */
    @GetMapping("/available")
    public ResponseEntity<List<StrategyInfo>> getAvailableStrategies() {
        logger.debug("Fetching available strategies");

        List<StrategyInfo> strategies = new ArrayList<>();

        for (Map.Entry<String, Class<? extends TradingStrategy>> entry :
                strategyRegistry.getAllStrategies().entrySet()) {
            try {
                TradingStrategy instance = strategyRegistry.createStrategy(entry.getKey());
                StrategyInfo info = new StrategyInfo();
                info.setStrategyId(instance.getStrategyId());
                info.setStrategyName(instance.getStrategyName());
                info.setDescription(instance.getDescription());
                strategies.add(info);
            } catch (Exception e) {
                logger.error("Failed to instantiate strategy: {}", entry.getKey(), e);
            }
        }

        for (Map.Entry<String, TradingStrategy> entry :
                strategyRegistry.getAllStrategyInstances().entrySet()) {
            try {
                TradingStrategy instance = entry.getValue();
                StrategyInfo info = new StrategyInfo();
                info.setStrategyId(instance.getStrategyId());
                info.setStrategyName(instance.getStrategyName());
                info.setDescription(instance.getDescription());
                strategies.add(info);
            } catch (Exception e) {
                logger.error("Failed to get instance-based strategy info: {}", entry.getKey(), e);
            }
        }

        logger.info("Returning {} available strategies", strategies.size());
        return ResponseEntity.ok(strategies);
    }

    /**
     * Get details of a specific strategy.
     */
    @GetMapping("/{strategyId}")
    public ResponseEntity<?> getStrategy(@PathVariable String strategyId) {
        logger.debug("Fetching strategy details: {}", strategyId);

        if (!strategyRegistry.isRegistered(strategyId)) {
            logger.warn("Strategy not found: {}", strategyId);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "Strategy not found: " + strategyId));
        }

        try {
            TradingStrategy instance = strategyRegistry.createStrategy(strategyId);
            StrategyInfo info = new StrategyInfo();
            info.setStrategyId(instance.getStrategyId());
            info.setStrategyName(instance.getStrategyName());
            info.setDescription(instance.getDescription());
            return ResponseEntity.ok(info);
        } catch (Exception e) {
            logger.error("Failed to get strategy details: {}", strategyId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "Failed to get strategy: " + e.getMessage()));
        }
    }

    /**
     * Assign a strategy to a client account.
     * Validates duplicate assignment and instrument universe limit.
     */
    @PostMapping("/{clientId}/assign")
    public ResponseEntity<?> assignStrategy(
            @PathVariable String clientId,
            @RequestBody AssignStrategyRequest request) {

        logger.info("Assigning strategy '{}' to client: {}", request.getStrategyId(), clientId);

        // Validate strategy exists in registry
        if (!strategyRegistry.isRegistered(request.getStrategyId())) {
            logger.warn("Strategy not found: {}", request.getStrategyId());
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "Strategy not found: " + request.getStrategyId()));
        }

        // Check if clientId + strategyId is already active (HTTP 409)
        Map<String, TradingStrategy> clientStrategies = activeStrategies.getOrDefault(clientId, Map.of());
        if (clientStrategies.containsKey(request.getStrategyId())) {
            logger.warn("Client {} already has active strategy: {}", clientId, request.getStrategyId());
            return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", "Strategy '" + request.getStrategyId()
                        + "' is already active for client " + clientId));
        }

        // Validate combined deduplicated instrument universe limit (HTTP 400)
        Set<String> combinedUniverse = new HashSet<>();
        Map<String, List<String>> clientUniverses = strategyUniverses.getOrDefault(clientId, Map.of());
        for (List<String> existingUniverse : clientUniverses.values()) {
            if (existingUniverse != null) {
                combinedUniverse.addAll(existingUniverse);
            }
        }
        if (request.getUniverse() != null) {
            combinedUniverse.addAll(request.getUniverse());
        }
        int limit = strategyLimitProperties.getMaxInstrumentsPerClient();
        if (combinedUniverse.size() > limit) {
            logger.warn("Client {} would exceed instrument limit: {} > {}",
                    clientId, combinedUniverse.size(), limit);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", "Combined instrument universe (" + combinedUniverse.size()
                        + ") exceeds limit (" + limit + ")"));
        }

        try {
            TradingStrategy strategy = strategyRegistry.createStrategy(request.getStrategyId());

            StrategyConfig config = new StrategyConfig(
                clientId, request.getStrategyId(), request.getUniverse());
            if (request.getParameters() != null) {
                config.setParameters(request.getParameters());
            }
            strategy.initialize(config);

            activeStrategies.computeIfAbsent(clientId, k -> new ConcurrentHashMap<>())
                    .put(request.getStrategyId(), strategy);
            strategyUniverses.computeIfAbsent(clientId, k -> new ConcurrentHashMap<>())
                    .put(request.getStrategyId(), request.getUniverse() != null ? request.getUniverse() : List.of());

            // Persist assignment
            try {
                assignmentStore.save(new StrategyAssignment(
                        clientId, request.getStrategyId(), request.getUniverse(), request.getParameters()));
            } catch (Exception e) {
                logger.error("Failed to persist assignment for client {}: {}", clientId, e.getMessage(), e);
            }

            logger.info("Strategy '{}' assigned to client: {}", request.getStrategyId(), clientId);
            return ResponseEntity.ok(Map.of(
                "message", "Strategy assigned successfully",
                "clientId", clientId,
                "strategyId", request.getStrategyId(),
                "status", strategy.getStatus().toString()
            ));
        } catch (Exception e) {
            logger.error("Failed to assign strategy to client {}: {}", clientId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "Failed to assign strategy: " + e.getMessage()));
        }
    }

    /**
     * List all active strategies for a client.
     * Returns empty list with HTTP 200 if no active strategies.
     */
    @GetMapping("/{clientId}/active")
    public ResponseEntity<List<ActiveStrategyInfo>> getActiveStrategy(@PathVariable String clientId) {
        logger.debug("Fetching active strategies for client: {}", clientId);

        Map<String, TradingStrategy> clientStrategies = activeStrategies.getOrDefault(clientId, Map.of());
        List<ActiveStrategyInfo> result = new ArrayList<>();

        for (TradingStrategy strategy : clientStrategies.values()) {
            ActiveStrategyInfo info = new ActiveStrategyInfo();
            info.setStrategyId(strategy.getStrategyId());
            info.setStrategyName(strategy.getStrategyName());
            info.setStatus(strategy.getStatus().toString());
            info.setRunning(strategy.isRunning());
            result.add(info);
        }

        return ResponseEntity.ok(result);
    }

    /**
     * Start a specific strategy for a client.
     */
    @PostMapping("/{clientId}/{strategyId}/start")
    public ResponseEntity<?> startStrategy(@PathVariable String clientId,
                                           @PathVariable String strategyId) {
        logger.info("Starting strategy '{}' for client: {}", strategyId, clientId);

        TradingStrategy strategy = activeStrategies.getOrDefault(clientId, Map.of()).get(strategyId);
        if (strategy == null) {
            logger.warn("No active strategy '{}' for client: {}", strategyId, clientId);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "No active strategy '" + strategyId + "' for client: " + clientId));
        }

        try {
            strategy.start();
            logger.info("Strategy '{}' started for client: {}", strategyId, clientId);
            return ResponseEntity.ok(Map.of(
                "message", "Strategy started successfully",
                "clientId", clientId,
                "strategyId", strategyId,
                "status", strategy.getStatus().toString()
            ));
        } catch (Exception e) {
            logger.error("Failed to start strategy '{}' for client {}: {}", strategyId, clientId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "Failed to start strategy: " + e.getMessage()));
        }
    }

    /**
     * Stop a specific strategy for a client.
     * Does NOT delete the persisted assignment.
     */
    @PostMapping("/{clientId}/{strategyId}/stop")
    public ResponseEntity<?> stopStrategy(@PathVariable String clientId,
                                          @PathVariable String strategyId) {
        logger.info("Stopping strategy '{}' for client: {}", strategyId, clientId);

        TradingStrategy strategy = activeStrategies.getOrDefault(clientId, Map.of()).get(strategyId);
        if (strategy == null) {
            logger.warn("No active strategy '{}' for client: {}", strategyId, clientId);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "No active strategy '" + strategyId + "' for client: " + clientId));
        }

        try {
            strategy.stop();
            logger.info("Strategy '{}' stopped for client: {}", strategyId, clientId);
            return ResponseEntity.ok(Map.of(
                "message", "Strategy stopped successfully",
                "clientId", clientId,
                "strategyId", strategyId,
                "status", strategy.getStatus().toString()
            ));
        } catch (Exception e) {
            logger.error("Failed to stop strategy '{}' for client {}: {}", strategyId, clientId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "Failed to stop strategy: " + e.getMessage()));
        }
    }

    /**
     * Unassign a specific strategy from a client.
     * Stops and destroys the strategy, removes from in-memory map,
     * and deletes the persisted assignment.
     */
    @PostMapping("/{clientId}/{strategyId}/unassign")
    public ResponseEntity<?> unassignStrategy(@PathVariable String clientId,
                                              @PathVariable String strategyId) {
        logger.info("Unassigning strategy '{}' for client: {}", strategyId, clientId);

        Map<String, TradingStrategy> clientStrategies = activeStrategies.get(clientId);
        if (clientStrategies == null) {
            logger.warn("No active strategies for client: {}", clientId);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "No active strategy '" + strategyId + "' for client: " + clientId));
        }

        TradingStrategy strategy = clientStrategies.get(strategyId);
        if (strategy == null) {
            logger.warn("No active strategy '{}' for client: {}", strategyId, clientId);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "No active strategy '" + strategyId + "' for client: " + clientId));
        }

        try {
            if (strategy.isRunning()) {
                strategy.stop();
            }
            strategy.destroy();
        } catch (Exception e) {
            logger.error("Error during strategy cleanup for client {}: {}", clientId, e.getMessage(), e);
        }

        clientStrategies.remove(strategyId);
        if (clientStrategies.isEmpty()) {
            activeStrategies.remove(clientId);
        }

        // Clean up universe tracking
        Map<String, List<String>> clientUnivs = strategyUniverses.get(clientId);
        if (clientUnivs != null) {
            clientUnivs.remove(strategyId);
            if (clientUnivs.isEmpty()) {
                strategyUniverses.remove(clientId);
            }
        }

        try {
            assignmentStore.delete(clientId, strategyId);
        } catch (Exception e) {
            logger.error("Failed to delete persisted assignment for client {}, strategy {}: {}",
                    clientId, strategyId, e.getMessage(), e);
        }

        logger.info("Strategy '{}' unassigned from client: {}", strategyId, clientId);
        return ResponseEntity.ok(Map.of(
            "message", "Strategy unassigned successfully",
            "clientId", clientId,
            "strategyId", strategyId
        ));
    }

    /**
     * Pause a specific strategy for a client.
     */
    @PostMapping("/{clientId}/{strategyId}/pause")
    public ResponseEntity<?> pauseStrategy(@PathVariable String clientId,
                                           @PathVariable String strategyId) {
        logger.info("Pausing strategy '{}' for client: {}", strategyId, clientId);

        TradingStrategy strategy = activeStrategies.getOrDefault(clientId, Map.of()).get(strategyId);
        if (strategy == null) {
            logger.warn("No active strategy '{}' for client: {}", strategyId, clientId);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "No active strategy '" + strategyId + "' for client: " + clientId));
        }

        try {
            strategy.pause();
            logger.info("Strategy '{}' paused for client: {}", strategyId, clientId);
            return ResponseEntity.ok(Map.of(
                "message", "Strategy paused successfully",
                "clientId", clientId,
                "strategyId", strategyId,
                "status", strategy.getStatus().toString()
            ));
        } catch (Exception e) {
            logger.error("Failed to pause strategy '{}' for client {}: {}", strategyId, clientId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "Failed to pause strategy: " + e.getMessage()));
        }
    }

    /**
     * Resume a paused strategy for a client.
     */
    @PostMapping("/{clientId}/{strategyId}/resume")
    public ResponseEntity<?> resumeStrategy(@PathVariable String clientId,
                                            @PathVariable String strategyId) {
        logger.info("Resuming strategy '{}' for client: {}", strategyId, clientId);

        TradingStrategy strategy = activeStrategies.getOrDefault(clientId, Map.of()).get(strategyId);
        if (strategy == null) {
            logger.warn("No active strategy '{}' for client: {}", strategyId, clientId);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "No active strategy '" + strategyId + "' for client: " + clientId));
        }

        try {
            strategy.resume();
            logger.info("Strategy '{}' resumed for client: {}", strategyId, clientId);
            return ResponseEntity.ok(Map.of(
                "message", "Strategy resumed successfully",
                "clientId", clientId,
                "strategyId", strategyId,
                "status", strategy.getStatus().toString()
            ));
        } catch (Exception e) {
            logger.error("Failed to resume strategy '{}' for client {}: {}", strategyId, clientId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "Failed to resume strategy: " + e.getMessage()));
        }
    }

    /**
     * Get the status of a specific strategy for a client.
     */
    @GetMapping("/{clientId}/{strategyId}/status")
    public ResponseEntity<?> getStrategyStatus(@PathVariable String clientId,
                                               @PathVariable String strategyId) {
        logger.debug("Fetching strategy status for client: {}, strategy: {}", clientId, strategyId);

        TradingStrategy strategy = activeStrategies.getOrDefault(clientId, Map.of()).get(strategyId);
        if (strategy == null) {
            logger.debug("No active strategy '{}' for client: {}", strategyId, clientId);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "No active strategy '" + strategyId + "' for client: " + clientId));
        }

        Map<String, Object> response = new HashMap<>();
        response.put("clientId", clientId);
        response.put("strategyId", strategy.getStrategyId());
        response.put("status", strategy.getStatus().toString());
        response.put("isRunning", strategy.isRunning());
        return ResponseEntity.ok(response);
    }

    /**
     * Get metrics for a specific strategy.
     */
    @GetMapping("/{clientId}/{strategyId}/metrics")
    public ResponseEntity<?> getStrategyMetrics(@PathVariable String clientId,
                                                @PathVariable String strategyId) {
        logger.debug("Fetching strategy metrics for client: {}, strategy: {}", clientId, strategyId);

        TradingStrategy strategy = activeStrategies.getOrDefault(clientId, Map.of()).get(strategyId);
        if (strategy == null) {
            logger.debug("No active strategy '{}' for client: {}", strategyId, clientId);
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "No active strategy '" + strategyId + "' for client: " + clientId));
        }

        StrategyMetrics metrics = strategy.getMetrics();
        Map<String, Object> response = new HashMap<>();
        response.put("clientId", clientId);
        response.put("strategyId", strategy.getStrategyId());
        response.put("totalOrders", metrics.getTotalOrders());
        response.put("successfulOrders", metrics.getSuccessfulOrders());
        response.put("failedOrders", metrics.getFailedOrders());
        response.put("successRate", metrics.getSuccessRate());
        response.put("totalPnl", metrics.getTotalPnl());
        response.put("sharpeRatio", metrics.getSharpeRatio());
        response.put("maxDrawdown", metrics.getMaxDrawdown());
        response.put("uptimeSeconds", metrics.getUptimeSeconds());
        return ResponseEntity.ok(response);
    }

    /**
     * Programmatically assign a strategy to a client without HTTP and without persisting.
     * Used by StrategyAssignmentInitializer on startup to restore persisted assignments.
     * Does NOT call assignmentStore.save() since the assignment is already persisted.
     */
    public void assignStrategyProgrammatically(String clientId, String strategyId,
                                        List<String> universe, Map<String, Object> parameters) {
        Map<String, TradingStrategy> clientStrategies = activeStrategies.getOrDefault(clientId, Map.of());
        if (clientStrategies.containsKey(strategyId)) {
            logger.warn("Client {} already has active strategy '{}', skipping programmatic assign",
                    clientId, strategyId);
            return;
        }

        TradingStrategy strategy = strategyRegistry.createStrategy(strategyId);

        StrategyConfig config = new StrategyConfig(clientId, strategyId, universe);
        if (parameters != null) {
            config.setParameters(parameters);
        }

        strategy.initialize(config);
        activeStrategies.computeIfAbsent(clientId, k -> new ConcurrentHashMap<>())
                .put(strategyId, strategy);
        strategyUniverses.computeIfAbsent(clientId, k -> new ConcurrentHashMap<>())
                .put(strategyId, universe != null ? universe : List.of());

        logger.info("Strategy '{}' programmatically assigned to client: {}", strategyId, clientId);
    }

    /**
     * Check if any active strategy instance is using the given strategyId.
     * Scans all clients' inner maps.
     */
    public boolean isStrategyActive(String strategyId) {
        return activeStrategies.values().stream()
                .flatMap(innerMap -> innerMap.values().stream())
                .anyMatch(s -> strategyId.equals(s.getStrategyId())
                        && (s.getStatus() == StrategyStatus.RUNNING || s.getStatus() == StrategyStatus.PAUSED));
    }

    // --- Inner DTO classes ---

    /**
     * DTO for strategy information.
     */
    public static class StrategyInfo {
        private String strategyId;
        private String strategyName;
        private String description;

        public String getStrategyId() { return strategyId; }
        public void setStrategyId(String strategyId) { this.strategyId = strategyId; }
        public String getStrategyName() { return strategyName; }
        public void setStrategyName(String strategyName) { this.strategyName = strategyName; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
    }

    /**
     * DTO for strategy assignment request.
     */
    public static class AssignStrategyRequest {
        private String strategyId;
        private List<String> universe;
        private Map<String, Object> parameters;

        public String getStrategyId() { return strategyId; }
        public void setStrategyId(String strategyId) { this.strategyId = strategyId; }
        public List<String> getUniverse() { return universe; }
        public void setUniverse(List<String> universe) { this.universe = universe; }
        public Map<String, Object> getParameters() { return parameters; }
        public void setParameters(Map<String, Object> parameters) { this.parameters = parameters; }
    }

    /**
     * DTO for active strategy info returned by the list endpoint.
     */
    public static class ActiveStrategyInfo {
        private String strategyId;
        private String strategyName;
        private String status;
        private boolean isRunning;

        public String getStrategyId() { return strategyId; }
        public void setStrategyId(String strategyId) { this.strategyId = strategyId; }
        public String getStrategyName() { return strategyName; }
        public void setStrategyName(String strategyName) { this.strategyName = strategyName; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public boolean isRunning() { return isRunning; }
        public void setRunning(boolean running) { isRunning = running; }
    }
}
