package vpg.cloudtrading.dhan.controller;

import java.util.Collection;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vpg.cloudtrading.dhan.strategy.ta4j.RuleMetadata;
import vpg.cloudtrading.dhan.strategy.ta4j.RuleRegistry;

/**
 * REST endpoint exposing available rule types with their parameters.
 */
@RestController
@RequestMapping("/api/rules")
public class RuleRegistryController {

    private final RuleRegistry ruleRegistry;

    public RuleRegistryController(RuleRegistry ruleRegistry) {
        this.ruleRegistry = ruleRegistry;
    }

    /**
     * Return the complete list of available rule types.
     */
    @GetMapping
    public ResponseEntity<Collection<RuleMetadata>> getAllRules() {
        return ResponseEntity.ok(ruleRegistry.getAllMetadata().values());
    }
}
