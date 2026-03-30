package vpg.cloudtrading.dhan.model;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Request model for placing an order.
 * Maps to Dhan API format with securityId and validity fields.
 */
public class OrderRequest {
    @JsonProperty("dhanClientId")
    private String clientId;
    
    @JsonProperty("securityId")
    private String securityId;
    
    private String exchangeSegment;
    private TransactionType transactionType;
    private OrderType orderType;
    private ProductType productType;
    
    @JsonProperty("validity")
    private String validity; // DAY or IOC
    
    private int quantity;
    private BigDecimal price;
    private BigDecimal triggerPrice;

    // Getters and setters
    public String getClientId() { return clientId; }
    public void setClientId(String clientId) { this.clientId = clientId; }

    public String getSecurityId() { return securityId; }
    public void setSecurityId(String securityId) { this.securityId = securityId; }

    public String getExchangeSegment() { return exchangeSegment; }
    public void setExchangeSegment(String exchangeSegment) { this.exchangeSegment = exchangeSegment; }

    public TransactionType getTransactionType() { return transactionType; }
    public void setTransactionType(TransactionType transactionType) { this.transactionType = transactionType; }

    public OrderType getOrderType() { return orderType; }
    public void setOrderType(OrderType orderType) { this.orderType = orderType; }

    public ProductType getProductType() { return productType; }
    public void setProductType(ProductType productType) { this.productType = productType; }

    public String getValidity() { return validity; }
    public void setValidity(String validity) { this.validity = validity; }

    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }

    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }

    public BigDecimal getTriggerPrice() { return triggerPrice; }
    public void setTriggerPrice(BigDecimal triggerPrice) { this.triggerPrice = triggerPrice; }
}
