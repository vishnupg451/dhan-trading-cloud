package vpg.cloudtrading.dhan.strategy.ta4j;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import vpg.cloudtrading.dhan.model.ExchangeSegment;
import vpg.cloudtrading.dhan.model.OrderType;
import vpg.cloudtrading.dhan.model.ProductType;

/**
 * Validates JSON strategy definitions before persistence.
 * Collects ALL errors (doesn't fail fast) and returns structured ValidationResult.
 *
 * Validates: Requirements 2.1, 2.2, 2.5, 9.1, 9.2, 9.3, 9.4, 9.5, 9.7
 */
@Component
public class StrategyDefinitionValidator {

    private static final Set<String> BUILT_IN_SOURCES = Set.of("OPEN", "HIGH", "LOW", "CLOSE", "VOLUME");

    private final IndicatorRegistry indicatorRegistry;
    private final RuleRegistry ruleRegistry;

    public StrategyDefinitionValidator(IndicatorRegistry indicatorRegistry, RuleRegistry ruleRegistry) {
        this.indicatorRegistry = indicatorRegistry;
        this.ruleRegistry = ruleRegistry;
    }

    public ValidationResult validate(StrategyDefinition definition) {
        List<ValidationError> errors = new ArrayList<>();

        if (definition == null) {
            errors.add(new ValidationError("strategyDefinition", "Strategy definition must not be null"));
            return new ValidationResult(false, errors);
        }

        validateRequiredFields(definition, errors);
        validateIndicators(definition, errors);
        validateRules(definition, errors);
        validateOrderConfig(definition.orderConfig(), errors);

        return errors.isEmpty()
                ? new ValidationResult(true, List.of())
                : new ValidationResult(false, List.copyOf(errors));
    }

    // --- Required field validation ---

    private void validateRequiredFields(StrategyDefinition def, List<ValidationError> errors) {
        if (isBlank(def.strategyId())) {
            errors.add(new ValidationError("strategyId", "strategyId is required"));
        }
        if (isBlank(def.strategyName())) {
            errors.add(new ValidationError("strategyName", "strategyName is required"));
        }
        if (def.indicators() == null || def.indicators().isEmpty()) {
            errors.add(new ValidationError("indicators", "indicators is required and must not be empty"));
        }
        if (def.entryRules() == null || def.entryRules().isEmpty()) {
            errors.add(new ValidationError("entryRules", "entryRules is required and must not be empty"));
        }
        if (isBlank(def.entryComposition())) {
            errors.add(new ValidationError("entryComposition", "entryComposition is required"));
        }
        if (def.exitRules() == null || def.exitRules().isEmpty()) {
            errors.add(new ValidationError("exitRules", "exitRules is required and must not be empty"));
        }
        if (isBlank(def.exitComposition())) {
            errors.add(new ValidationError("exitComposition", "exitComposition is required"));
        }
        if (def.orderConfig() == null) {
            errors.add(new ValidationError("orderConfig", "orderConfig is required"));
        }
        if (def.riskManagement() == null) {
            errors.add(new ValidationError("riskManagement", "riskManagement is required"));
        }
        if (def.universe() == null || def.universe().isEmpty()) {
            errors.add(new ValidationError("universe", "universe is required and must not be empty"));
        }
    }

    // --- Indicator validation ---

    private void validateIndicators(StrategyDefinition def, List<ValidationError> errors) {
        if (def.indicators() == null || def.indicators().isEmpty()) {
            return; // Already reported as missing required field
        }

        Set<String> indicatorIds = new HashSet<>();
        for (int i = 0; i < def.indicators().size(); i++) {
            IndicatorDefinition ind = def.indicators().get(i);
            String prefix = "indicators[" + i + "]";

            if (isBlank(ind.id())) {
                errors.add(new ValidationError(prefix + ".id", "Indicator id is required"));
            } else {
                indicatorIds.add(ind.id());
            }

            // Validate type exists in registry
            if (isBlank(ind.type())) {
                errors.add(new ValidationError(prefix + ".type", "Indicator type is required"));
            } else if (!indicatorRegistry.isRegistered(ind.type())) {
                errors.add(new ValidationError(prefix + ".type",
                        "Unknown indicator type: " + ind.type()));
            } else {
                // Validate required parameters
                validateIndicatorParams(ind, prefix, errors);
            }

            // Validate source reference
            validateSourceReference(ind, prefix, indicatorIds, errors);
        }

        // Detect circular dependencies
        detectCircularDependencies(def.indicators(), errors);
    }

    private void validateIndicatorParams(IndicatorDefinition ind, String prefix, List<ValidationError> errors) {
        IndicatorMetadata meta = indicatorRegistry.getAllMetadata().get(ind.type());
        if (meta == null || meta.requiredParams() == null) {
            return;
        }
        for (ParamMetadata paramMeta : meta.requiredParams()) {
            if (!paramMeta.required()) {
                continue;
            }
            String paramName = paramMeta.name();
            // "source" is handled separately via the source field
            if ("source".equals(paramName)) {
                continue;
            }
            Map<String, Object> params = ind.params() != null ? ind.params() : Map.of();
            Object value = params.get(paramName);
            if (value == null) {
                errors.add(new ValidationError(prefix + ".params." + paramName,
                        "Required parameter '" + paramName + "' is missing for indicator type " + ind.type()));
            } else if (value instanceof Number n) {
                // Validate numeric params are positive where applicable
                if ("int".equals(paramMeta.type()) && n.intValue() <= 0) {
                    errors.add(new ValidationError(prefix + ".params." + paramName,
                            "Parameter '" + paramName + "' must be > 0"));
                }
                if ("double".equals(paramMeta.type()) && n.doubleValue() <= 0) {
                    errors.add(new ValidationError(prefix + ".params." + paramName,
                            "Parameter '" + paramName + "' must be > 0"));
                }
            }
        }
    }

    private void validateSourceReference(IndicatorDefinition ind, String prefix,
                                         Set<String> indicatorIds, List<ValidationError> errors) {
        String source = ind.source();
        if (source == null || source.isBlank()) {
            return; // Source is optional; defaults to CLOSE in the registry
        }
        if (!BUILT_IN_SOURCES.contains(source) && !indicatorIds.contains(source)) {
            errors.add(new ValidationError(prefix + ".source",
                    "Source '" + source + "' is not a built-in source or a defined indicator ID"));
        }
    }

    private void detectCircularDependencies(List<IndicatorDefinition> indicators, List<ValidationError> errors) {
        // Build adjacency: indicator ID → source indicator ID (if source references another indicator)
        Map<String, String> sourceMap = new LinkedHashMap<>();
        Set<String> indicatorIds = new HashSet<>();
        for (IndicatorDefinition ind : indicators) {
            if (ind.id() != null) {
                indicatorIds.add(ind.id());
            }
        }
        for (IndicatorDefinition ind : indicators) {
            if (ind.id() != null && ind.source() != null
                    && !BUILT_IN_SOURCES.contains(ind.source())
                    && indicatorIds.contains(ind.source())) {
                sourceMap.put(ind.id(), ind.source());
            }
        }

        // Detect cycles using DFS with path tracking
        Set<String> visited = new HashSet<>();
        for (String id : sourceMap.keySet()) {
            if (!visited.contains(id)) {
                List<String> path = new ArrayList<>();
                Set<String> inStack = new HashSet<>();
                if (hasCycle(id, sourceMap, visited, inStack, path)) {
                    errors.add(new ValidationError("indicators",
                            "Cycle detected: " + String.join(" → ", path)));
                    return; // Report first cycle found
                }
            }
        }
    }

    private boolean hasCycle(String node, Map<String, String> sourceMap,
                             Set<String> visited, Set<String> inStack, List<String> path) {
        visited.add(node);
        inStack.add(node);
        path.add(node);

        String dependency = sourceMap.get(node);
        if (dependency != null) {
            if (inStack.contains(dependency)) {
                // Found cycle — trim path to start from the cycle entry point
                path.add(dependency);
                int cycleStart = path.indexOf(dependency);
                List<String> cyclePath = new ArrayList<>(path.subList(cycleStart, path.size()));
                path.clear();
                path.addAll(cyclePath);
                return true;
            }
            if (!visited.contains(dependency)) {
                if (hasCycle(dependency, sourceMap, visited, inStack, path)) {
                    return true;
                }
            }
        }

        inStack.remove(node);
        path.remove(path.size() - 1);
        return false;
    }

    // --- Rule validation ---

    private void validateRules(StrategyDefinition def, List<ValidationError> errors) {
        Set<String> indicatorIds = new HashSet<>();
        if (def.indicators() != null) {
            for (IndicatorDefinition ind : def.indicators()) {
                if (ind.id() != null) {
                    indicatorIds.add(ind.id());
                }
            }
        }

        validateRuleList(def.entryRules(), "entryRules", indicatorIds, errors);
        validateRuleList(def.exitRules(), "exitRules", indicatorIds, errors);
    }

    private void validateRuleList(List<RuleDefinition> rules, String listName,
                                   Set<String> indicatorIds, List<ValidationError> errors) {
        if (rules == null || rules.isEmpty()) {
            return; // Already reported as missing required field
        }
        for (int i = 0; i < rules.size(); i++) {
            RuleDefinition rule = rules.get(i);
            String prefix = listName + "[" + i + "]";

            if (isBlank(rule.id())) {
                errors.add(new ValidationError(prefix + ".id", "Rule id is required"));
            }
            if (isBlank(rule.type())) {
                errors.add(new ValidationError(prefix + ".type", "Rule type is required"));
            } else if (!ruleRegistry.isRegistered(rule.type())) {
                errors.add(new ValidationError(prefix + ".type",
                        "Unknown rule type: " + rule.type()));
            }

            // Validate indicator references in rule params (left/right)
            validateRuleIndicatorRefs(rule, prefix, indicatorIds, errors);
        }
    }

    private void validateRuleIndicatorRefs(RuleDefinition rule, String prefix,
                                            Set<String> indicatorIds, List<ValidationError> errors) {
        if (rule.params() == null) {
            return;
        }
        for (String paramKey : List.of("left", "right", "indicator", "closePrice")) {
            Object val = rule.params().get(paramKey);
            if (val instanceof String ref) {
                if (!BUILT_IN_SOURCES.contains(ref) && !indicatorIds.contains(ref)) {
                    // Check if it's a numeric string (allowed as constant)
                    try {
                        Double.parseDouble(ref);
                    } catch (NumberFormatException e) {
                        errors.add(new ValidationError(prefix + ".params." + paramKey,
                                "Reference '" + ref + "' is not a valid indicator ID or built-in source"));
                    }
                }
            }
        }
    }

    // --- OrderConfig validation ---

    private void validateOrderConfig(OrderConfig orderConfig, List<ValidationError> errors) {
        if (orderConfig == null) {
            return; // Already reported as missing required field
        }
        if (orderConfig.quantity() <= 0) {
            errors.add(new ValidationError("orderConfig.quantity", "quantity must be > 0"));
        }
        if (!isValidEnum(OrderType.class, orderConfig.orderType())) {
            errors.add(new ValidationError("orderConfig.orderType",
                    "Invalid orderType: " + orderConfig.orderType()
                            + ". Valid values: " + Arrays.toString(OrderType.values())));
        }
        if (!isValidEnum(ProductType.class, orderConfig.productType())) {
            errors.add(new ValidationError("orderConfig.productType",
                    "Invalid productType: " + orderConfig.productType()
                            + ". Valid values: " + Arrays.toString(ProductType.values())));
        }
        if (!isValidEnum(ExchangeSegment.class, orderConfig.exchangeSegment())) {
            errors.add(new ValidationError("orderConfig.exchangeSegment",
                    "Invalid exchangeSegment: " + orderConfig.exchangeSegment()
                            + ". Valid values: " + Arrays.toString(ExchangeSegment.values())));
        }
    }

    // --- Utility methods ---

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private <E extends Enum<E>> boolean isValidEnum(Class<E> enumClass, String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        try {
            Enum.valueOf(enumClass, value);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
