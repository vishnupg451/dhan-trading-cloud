package vpg.cloudtrading.dhan.model;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Model representing an order from Dhan API.
 */
public class Order {
    @JsonProperty("dhanClientId")
    private String dhanClientId;
    
    @JsonProperty("orderId")
    private String orderId;
    
    @JsonProperty("exchangeOrderId")
    private String exchangeOrderId;
    
    @JsonProperty("correlationId")
    private String correlationId;
    
    @JsonProperty("orderStatus")
    private String orderStatus; // TRANSIT, PENDING, REJECTED, CANCELLED, TRADED, EXPIRED
    
    @JsonProperty("transactionType")
    private String transactionType; // BUY, SELL
    
    @JsonProperty("exchangeSegment")
    private String exchangeSegment;
    
    @JsonProperty("productType")
    private String productType;
    
    @JsonProperty("orderType")
    private String orderType;
    
    @JsonProperty("validity")
    private String validity;
    
    @JsonProperty("tradingSymbol")
    private String tradingSymbol;
    
    @JsonProperty("securityId")
    private String securityId;
    
    @JsonProperty("quantity")
    private int quantity;
    
    @JsonProperty("disclosedQuantity")
    private int disclosedQuantity;
    
    @JsonProperty("price")
    private BigDecimal price;
    
    @JsonProperty("triggerPrice")
    private BigDecimal triggerPrice;
    
    @JsonProperty("afterMarketOrder")
    private Boolean afterMarketOrder;
    
    @JsonProperty("boProfitValue")
    private BigDecimal boProfitValue;
    
    @JsonProperty("boStopLossValue")
    private BigDecimal boStopLossValue;
    
    @JsonProperty("legName")
    private String legName; // ENTRY_LEG, TARGET_LEG, STOP_LOSS_LEG
    
    @JsonProperty("createTime")
    private String createTime;
    
    @JsonProperty("updateTime")
    private String updateTime;
    
    @JsonProperty("exchangeTime")
    private String exchangeTime;
    
    @JsonProperty("drvExpiryDate")
    private String drvExpiryDate;
    
    @JsonProperty("drvOptionType")
    private String drvOptionType; // CALL, PUT
    
    @JsonProperty("drvStrikePrice")
    private BigDecimal drvStrikePrice;
    
    @JsonProperty("omsErrorCode")
    private String omsErrorCode;
    
    @JsonProperty("omsErrorDescription")
    private String omsErrorDescription;
    
    @JsonProperty("algoId")
    private String algoId;
    
    @JsonProperty("remainingQuantity")
    private int remainingQuantity;
    
    @JsonProperty("averageTradedPrice")
    private BigDecimal averageTradedPrice;
    
    @JsonProperty("filledQty")
    private int filledQty;

    // Getters and setters
    public String getDhanClientId() { return dhanClientId; }
    public void setDhanClientId(String dhanClientId) { this.dhanClientId = dhanClientId; }

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }

    public String getExchangeOrderId() { return exchangeOrderId; }
    public void setExchangeOrderId(String exchangeOrderId) { this.exchangeOrderId = exchangeOrderId; }

    public String getCorrelationId() { return correlationId; }
    public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }

    public String getOrderStatus() { return orderStatus; }
    public void setOrderStatus(String orderStatus) { this.orderStatus = orderStatus; }

    public String getTransactionType() { return transactionType; }
    public void setTransactionType(String transactionType) { this.transactionType = transactionType; }

    public String getExchangeSegment() { return exchangeSegment; }
    public void setExchangeSegment(String exchangeSegment) { this.exchangeSegment = exchangeSegment; }

    public String getProductType() { return productType; }
    public void setProductType(String productType) { this.productType = productType; }

    public String getOrderType() { return orderType; }
    public void setOrderType(String orderType) { this.orderType = orderType; }

    public String getValidity() { return validity; }
    public void setValidity(String validity) { this.validity = validity; }

    public String getTradingSymbol() { return tradingSymbol; }
    public void setTradingSymbol(String tradingSymbol) { this.tradingSymbol = tradingSymbol; }

    public String getSecurityId() { return securityId; }
    public void setSecurityId(String securityId) { this.securityId = securityId; }

    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }

    public int getDisclosedQuantity() { return disclosedQuantity; }
    public void setDisclosedQuantity(int disclosedQuantity) { this.disclosedQuantity = disclosedQuantity; }

    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }

    public BigDecimal getTriggerPrice() { return triggerPrice; }
    public void setTriggerPrice(BigDecimal triggerPrice) { this.triggerPrice = triggerPrice; }

    public Boolean getAfterMarketOrder() { return afterMarketOrder; }
    public void setAfterMarketOrder(Boolean afterMarketOrder) { this.afterMarketOrder = afterMarketOrder; }

    public BigDecimal getBoProfitValue() { return boProfitValue; }
    public void setBoProfitValue(BigDecimal boProfitValue) { this.boProfitValue = boProfitValue; }

    public BigDecimal getBoStopLossValue() { return boStopLossValue; }
    public void setBoStopLossValue(BigDecimal boStopLossValue) { this.boStopLossValue = boStopLossValue; }

    public String getLegName() { return legName; }
    public void setLegName(String legName) { this.legName = legName; }

    public String getCreateTime() { return createTime; }
    public void setCreateTime(String createTime) { this.createTime = createTime; }

    public String getUpdateTime() { return updateTime; }
    public void setUpdateTime(String updateTime) { this.updateTime = updateTime; }

    public String getExchangeTime() { return exchangeTime; }
    public void setExchangeTime(String exchangeTime) { this.exchangeTime = exchangeTime; }

    public String getDrvExpiryDate() { return drvExpiryDate; }
    public void setDrvExpiryDate(String drvExpiryDate) { this.drvExpiryDate = drvExpiryDate; }

    public String getDrvOptionType() { return drvOptionType; }
    public void setDrvOptionType(String drvOptionType) { this.drvOptionType = drvOptionType; }

    public BigDecimal getDrvStrikePrice() { return drvStrikePrice; }
    public void setDrvStrikePrice(BigDecimal drvStrikePrice) { this.drvStrikePrice = drvStrikePrice; }

    public String getOmsErrorCode() { return omsErrorCode; }
    public void setOmsErrorCode(String omsErrorCode) { this.omsErrorCode = omsErrorCode; }

    public String getOmsErrorDescription() { return omsErrorDescription; }
    public void setOmsErrorDescription(String omsErrorDescription) { this.omsErrorDescription = omsErrorDescription; }

    public String getAlgoId() { return algoId; }
    public void setAlgoId(String algoId) { this.algoId = algoId; }

    public int getRemainingQuantity() { return remainingQuantity; }
    public void setRemainingQuantity(int remainingQuantity) { this.remainingQuantity = remainingQuantity; }

    public BigDecimal getAverageTradedPrice() { return averageTradedPrice; }
    public void setAverageTradedPrice(BigDecimal averageTradedPrice) { this.averageTradedPrice = averageTradedPrice; }

    public int getFilledQty() { return filledQty; }
    public void setFilledQty(int filledQty) { this.filledQty = filledQty; }
}
