package vpg.cloudtrading.dhan.validation;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import vpg.cloudtrading.dhan.model.OrderType;

/**
 * Configuration properties for order validation.
 * All validation constraints are externalized to application.yml.
 */
@Configuration
@ConfigurationProperties(prefix = "dhan.order.validation")
public class OrderValidationConfig {

    /**
     * Minimum quantity allowed for an order.
     */
    private int minQuantity = 1;

    /**
     * Maximum quantity allowed for an order.
     */
    private int maxQuantity = 100000;

    /**
     * Lot size for quantity validation (quantity must be multiple of lot size).
     */
    private int lotSize = 1;

    /**
     * Minimum price allowed for an order.
     */
    private BigDecimal minPrice = new BigDecimal("0.01");

    /**
     * Maximum price allowed for an order.
     */
    private BigDecimal maxPrice = new BigDecimal("1000000.00");

    /**
     * Tick size for price validation (price must be multiple of tick size).
     */
    private BigDecimal tickSize = new BigDecimal("0.05");

    /**
     * List of supported order types.
     */
    private List<OrderType> supportedOrderTypes = List.of(
        OrderType.LIMIT,
        OrderType.MARKET,
        OrderType.STOP_LOSS,
        OrderType.STOP_LOSS_MARKET
    );

    /**
     * List of supported exchange segments.
     */
    private List<String> supportedExchangeSegments = List.of(
        "NSE_EQ",
        "NSE_FNO",
        "BSE_EQ",
        "BSE_FNO",
        "MCX_COMM"
    );

    /**
     * List of supported product types.
     */
    private List<String> supportedProductTypes = List.of(
        "CNC",
        "INTRADAY",
        "MARGIN",
        "MTF",
        "CO",
        "BO"
    );

    // Getters and setters
    public int getMinQuantity() {
        return minQuantity;
    }

    public void setMinQuantity(int minQuantity) {
        this.minQuantity = minQuantity;
    }

    public int getMaxQuantity() {
        return maxQuantity;
    }

    public void setMaxQuantity(int maxQuantity) {
        this.maxQuantity = maxQuantity;
    }

    public int getLotSize() {
        return lotSize;
    }

    public void setLotSize(int lotSize) {
        this.lotSize = lotSize;
    }

    public BigDecimal getMinPrice() {
        return minPrice;
    }

    public void setMinPrice(BigDecimal minPrice) {
        this.minPrice = minPrice;
    }

    public BigDecimal getMaxPrice() {
        return maxPrice;
    }

    public void setMaxPrice(BigDecimal maxPrice) {
        this.maxPrice = maxPrice;
    }

    public BigDecimal getTickSize() {
        return tickSize;
    }

    public void setTickSize(BigDecimal tickSize) {
        this.tickSize = tickSize;
    }

    public List<OrderType> getSupportedOrderTypes() {
        return supportedOrderTypes;
    }

    public void setSupportedOrderTypes(List<OrderType> supportedOrderTypes) {
        this.supportedOrderTypes = supportedOrderTypes;
    }

    public List<String> getSupportedExchangeSegments() {
        return supportedExchangeSegments;
    }

    public void setSupportedExchangeSegments(List<String> supportedExchangeSegments) {
        this.supportedExchangeSegments = supportedExchangeSegments;
    }

    public List<String> getSupportedProductTypes() {
        return supportedProductTypes;
    }

    public void setSupportedProductTypes(List<String> supportedProductTypes) {
        this.supportedProductTypes = supportedProductTypes;
    }
}
