package vpg.cloudtrading.dhan.model;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Model representing a trade from Dhan API.
 */
public class Trade {
    @JsonProperty("dhanClientId")
    private String dhanClientId;
    
    @JsonProperty("orderId")
    private String orderId;
    
    @JsonProperty("exchangeOrderId")
    private String exchangeOrderId;
    
    @JsonProperty("exchangeTradeId")
    private String exchangeTradeId;
    
    @JsonProperty("transactionType")
    private String transactionType; // BUY, SELL
    
    @JsonProperty("exchangeSegment")
    private String exchangeSegment;
    
    @JsonProperty("productType")
    private String productType;
    
    @JsonProperty("orderType")
    private String orderType;
    
    @JsonProperty("tradingSymbol")
    private String tradingSymbol;
    
    @JsonProperty("customSymbol")
    private String customSymbol;
    
    @JsonProperty("securityId")
    private String securityId;
    
    @JsonProperty("tradedQuantity")
    private int tradedQuantity;
    
    @JsonProperty("tradedPrice")
    private BigDecimal tradedPrice;
    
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

    // Getters and setters
    public String getDhanClientId() { return dhanClientId; }
    public void setDhanClientId(String dhanClientId) { this.dhanClientId = dhanClientId; }

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }

    public String getExchangeOrderId() { return exchangeOrderId; }
    public void setExchangeOrderId(String exchangeOrderId) { this.exchangeOrderId = exchangeOrderId; }

    public String getExchangeTradeId() { return exchangeTradeId; }
    public void setExchangeTradeId(String exchangeTradeId) { this.exchangeTradeId = exchangeTradeId; }

    public String getTransactionType() { return transactionType; }
    public void setTransactionType(String transactionType) { this.transactionType = transactionType; }

    public String getExchangeSegment() { return exchangeSegment; }
    public void setExchangeSegment(String exchangeSegment) { this.exchangeSegment = exchangeSegment; }

    public String getProductType() { return productType; }
    public void setProductType(String productType) { this.productType = productType; }

    public String getOrderType() { return orderType; }
    public void setOrderType(String orderType) { this.orderType = orderType; }

    public String getTradingSymbol() { return tradingSymbol; }
    public void setTradingSymbol(String tradingSymbol) { this.tradingSymbol = tradingSymbol; }

    public String getCustomSymbol() { return customSymbol; }
    public void setCustomSymbol(String customSymbol) { this.customSymbol = customSymbol; }

    public String getSecurityId() { return securityId; }
    public void setSecurityId(String securityId) { this.securityId = securityId; }

    public int getTradedQuantity() { return tradedQuantity; }
    public void setTradedQuantity(int tradedQuantity) { this.tradedQuantity = tradedQuantity; }

    public BigDecimal getTradedPrice() { return tradedPrice; }
    public void setTradedPrice(BigDecimal tradedPrice) { this.tradedPrice = tradedPrice; }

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
}
