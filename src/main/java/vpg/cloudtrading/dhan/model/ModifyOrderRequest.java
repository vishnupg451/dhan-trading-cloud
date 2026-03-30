package vpg.cloudtrading.dhan.model;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Request model for modifying an order.
 */
public class ModifyOrderRequest {
    @JsonProperty("dhanClientId")
    private String clientId;
    @JsonProperty("orderId")
    private String orderId;
    private int quantity;
    private BigDecimal price;
    private BigDecimal triggerPrice;
    private OrderType orderType;
    private String validity;

    // Getters and setters
    public String getClientId() { return clientId; }
    public void setClientId(String clientId) { this.clientId = clientId; }

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }

    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }

    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }

    public BigDecimal getTriggerPrice() { return triggerPrice; }
    public void setTriggerPrice(BigDecimal triggerPrice) { this.triggerPrice = triggerPrice; }

    public OrderType getOrderType() { return orderType; }
    public void setOrderType(OrderType orderType) { this.orderType = orderType; }

    public String getValidity() { return validity; }
    public void setValidity(String validity) { this.validity = validity; }
}
