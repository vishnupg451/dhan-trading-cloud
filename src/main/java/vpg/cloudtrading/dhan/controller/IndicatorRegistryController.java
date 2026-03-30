package vpg.cloudtrading.dhan.controller;

import java.util.Collection;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vpg.cloudtrading.dhan.strategy.ta4j.IndicatorMetadata;
import vpg.cloudtrading.dhan.strategy.ta4j.IndicatorRegistry;

/**
 * REST endpoint exposing available indicator types with their parameters and descriptions.
 */
@RestController
@RequestMapping("/api/indicators")
public class IndicatorRegistryController {

    private final IndicatorRegistry indicatorRegistry;

    public IndicatorRegistryController(IndicatorRegistry indicatorRegistry) {
        this.indicatorRegistry = indicatorRegistry;
    }

    /**
     * Return the complete list of available indicator types.
     */
    @GetMapping
    public ResponseEntity<Collection<IndicatorMetadata>> getAllIndicators() {
        return ResponseEntity.ok(indicatorRegistry.getAllMetadata().values());
    }
}
