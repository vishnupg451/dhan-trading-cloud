package vpg.cloudtrading.dhan.model;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Model representing a position from Dhan API.
 */
public class Position {
    @JsonProperty("dhanClientId")
    private String dhanClientId;
    
    @JsonProperty("tradingSymbol")
    private String tradingSymbol;
    
    @JsonProperty("securityId")
    private String securityId;
    
    @JsonProperty("positionType")
    private String positionType; // LONG, SHORT
    
    @JsonProperty("exchangeSegment")
    private String exchangeSegment;
    
    @JsonProperty("productType")
    private String productType;
    
    @JsonProperty("buyAvg")
    private BigDecimal buyAvg;
    
    @JsonProperty("costPrice")
    private BigDecimal costPrice;
    
    @JsonProperty("buyQty")
    private int buyQty;
    
    @JsonProperty("sellAvg")
    private BigDecimal sellAvg;
    
    @JsonProperty("sellQty")
    private int sellQty;
    
    @JsonProperty("netQty")
    private int netQty;
    
    @JsonProperty("realizedProfit")
    private BigDecimal realizedProfit;
    
    @JsonProperty("unrealizedProfit")
    private BigDecimal unrealizedProfit;
    
    @JsonProperty("rbiReferenceRate")
    private BigDecimal rbiReferenceRate;
    
    @JsonProperty("multiplier")
    private BigDecimal multiplier;
    
    @JsonProperty("carryForwardBuyQty")
    private int carryForwardBuyQty;
    
    @JsonProperty("carryForwardSellQty")
    private int carryForwardSellQty;
    
    @JsonProperty("carryForwardBuyValue")
    private BigDecimal carryForwardBuyValue;
    
    @JsonProperty("carryForwardSellValue")
    private BigDecimal carryForwardSellValue;
    
    @JsonProperty("dayBuyQty")
    private int dayBuyQty;
    
    @JsonProperty("daySellQty")
    private int daySellQty;
    
    @JsonProperty("dayBuyValue")
    private BigDecimal dayBuyValue;
    
    @JsonProperty("daySellValue")
    private BigDecimal daySellValue;
    
    @JsonProperty("drvExpiryDate")
    private String drvExpiryDate;
    
    @JsonProperty("drvOptionType")
    private String drvOptionType; // CALL, PUT
    
    @JsonProperty("drvStrikePrice")
    private BigDecimal drvStrikePrice;
    
    @JsonProperty("crossCurrency")
    private Boolean crossCurrency;

    // Getters and setters
    public String getDhanClientId() { return dhanClientId; }
    public void setDhanClientId(String dhanClientId) { this.dhanClientId = dhanClientId; }

    public String getTradingSymbol() { return tradingSymbol; }
    public void setTradingSymbol(String tradingSymbol) { this.tradingSymbol = tradingSymbol; }

    public String getSecurityId() { return securityId; }
    public void setSecurityId(String securityId) { this.securityId = securityId; }

    public String getPositionType() { return positionType; }
    public void setPositionType(String positionType) { this.positionType = positionType; }

    public String getExchangeSegment() { return exchangeSegment; }
    public void setExchangeSegment(String exchangeSegment) { this.exchangeSegment = exchangeSegment; }

    public String getProductType() { return productType; }
    public void setProductType(String productType) { this.productType = productType; }

    public BigDecimal getBuyAvg() { return buyAvg; }
    public void setBuyAvg(BigDecimal buyAvg) { this.buyAvg = buyAvg; }

    public BigDecimal getCostPrice() { return costPrice; }
    public void setCostPrice(BigDecimal costPrice) { this.costPrice = costPrice; }

    public int getBuyQty() { return buyQty; }
    public void setBuyQty(int buyQty) { this.buyQty = buyQty; }

    public BigDecimal getSellAvg() { return sellAvg; }
    public void setSellAvg(BigDecimal sellAvg) { this.sellAvg = sellAvg; }

    public int getSellQty() { return sellQty; }
    public void setSellQty(int sellQty) { this.sellQty = sellQty; }

    public int getNetQty() { return netQty; }
    public void setNetQty(int netQty) { this.netQty = netQty; }

    public BigDecimal getRealizedProfit() { return realizedProfit; }
    public void setRealizedProfit(BigDecimal realizedProfit) { this.realizedProfit = realizedProfit; }

    public BigDecimal getUnrealizedProfit() { return unrealizedProfit; }
    public void setUnrealizedProfit(BigDecimal unrealizedProfit) { this.unrealizedProfit = unrealizedProfit; }

    public BigDecimal getRbiReferenceRate() { return rbiReferenceRate; }
    public void setRbiReferenceRate(BigDecimal rbiReferenceRate) { this.rbiReferenceRate = rbiReferenceRate; }

    public BigDecimal getMultiplier() { return multiplier; }
    public void setMultiplier(BigDecimal multiplier) { this.multiplier = multiplier; }

    public int getCarryForwardBuyQty() { return carryForwardBuyQty; }
    public void setCarryForwardBuyQty(int carryForwardBuyQty) { this.carryForwardBuyQty = carryForwardBuyQty; }

    public int getCarryForwardSellQty() { return carryForwardSellQty; }
    public void setCarryForwardSellQty(int carryForwardSellQty) { this.carryForwardSellQty = carryForwardSellQty; }

    public BigDecimal getCarryForwardBuyValue() { return carryForwardBuyValue; }
    public void setCarryForwardBuyValue(BigDecimal carryForwardBuyValue) { this.carryForwardBuyValue = carryForwardBuyValue; }

    public BigDecimal getCarryForwardSellValue() { return carryForwardSellValue; }
    public void setCarryForwardSellValue(BigDecimal carryForwardSellValue) { this.carryForwardSellValue = carryForwardSellValue; }

    public int getDayBuyQty() { return dayBuyQty; }
    public void setDayBuyQty(int dayBuyQty) { this.dayBuyQty = dayBuyQty; }

    public int getDaySellQty() { return daySellQty; }
    public void setDaySellQty(int daySellQty) { this.daySellQty = daySellQty; }

    public BigDecimal getDayBuyValue() { return dayBuyValue; }
    public void setDayBuyValue(BigDecimal dayBuyValue) { this.dayBuyValue = dayBuyValue; }

    public BigDecimal getDaySellValue() { return daySellValue; }
    public void setDaySellValue(BigDecimal daySellValue) { this.daySellValue = daySellValue; }

    public String getDrvExpiryDate() { return drvExpiryDate; }
    public void setDrvExpiryDate(String drvExpiryDate) { this.drvExpiryDate = drvExpiryDate; }

    public String getDrvOptionType() { return drvOptionType; }
    public void setDrvOptionType(String drvOptionType) { this.drvOptionType = drvOptionType; }

    public BigDecimal getDrvStrikePrice() { return drvStrikePrice; }
    public void setDrvStrikePrice(BigDecimal drvStrikePrice) { this.drvStrikePrice = drvStrikePrice; }

    public Boolean getCrossCurrency() { return crossCurrency; }
    public void setCrossCurrency(Boolean crossCurrency) { this.crossCurrency = crossCurrency; }
}
