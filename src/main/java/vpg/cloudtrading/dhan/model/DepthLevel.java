package vpg.cloudtrading.dhan.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

/**
 * Model representing a single level in market depth.
 * Each level contains price, quantity, and order count.
 */
public record DepthLevel(
    @JsonProperty("price") BigDecimal price,
    @JsonProperty("quantity") long quantity,
    @JsonProperty("orders") int orders
) {
}
