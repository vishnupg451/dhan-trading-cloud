package vpg.cloudtrading.dhan.model;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Model representing a holding (delivery position) from Dhan API.
 */
public class Holding {
    @JsonProperty("exchange")
    private String exchange;
    
    @JsonProperty("tradingSymbol")
    private String tradingSymbol;
    
    @JsonProperty("securityId")
    private String securityId;
    
    @JsonProperty("isin")
    private String isin;
    
    @JsonProperty("totalQty")
    private int totalQty;
    
    @JsonProperty("dpQty")
    private int dpQty;
    
    @JsonProperty("t1Qty")
    private int t1Qty;
    
    @JsonProperty("mtf_t1_qty")
    private int mtfT1Qty;
    
    @JsonProperty("mtf_qty")
    private int mtfQty;
    
    @JsonProperty("availableQty")
    private int availableQty;
    
    @JsonProperty("collateralQty")
    private int collateralQty;
    
    @JsonProperty("avgCostPrice")
    private BigDecimal avgCostPrice;
    
    @JsonProperty("lastTradedPrice")
    private BigDecimal lastTradedPrice;

    // Getters and setters
    public String getExchange() { return exchange; }
    public void setExchange(String exchange) { this.exchange = exchange; }

    public String getTradingSymbol() { return tradingSymbol; }
    public void setTradingSymbol(String tradingSymbol) { this.tradingSymbol = tradingSymbol; }

    public String getSecurityId() { return securityId; }
    public void setSecurityId(String securityId) { this.securityId = securityId; }

    public String getIsin() { return isin; }
    public void setIsin(String isin) { this.isin = isin; }

    public int getTotalQty() { return totalQty; }
    public void setTotalQty(int totalQty) { this.totalQty = totalQty; }

    public int getDpQty() { return dpQty; }
    public void setDpQty(int dpQty) { this.dpQty = dpQty; }

    public int getT1Qty() { return t1Qty; }
    public void setT1Qty(int t1Qty) { this.t1Qty = t1Qty; }

    public int getMtfT1Qty() { return mtfT1Qty; }
    public void setMtfT1Qty(int mtfT1Qty) { this.mtfT1Qty = mtfT1Qty; }

    public int getMtfQty() { return mtfQty; }
    public void setMtfQty(int mtfQty) { this.mtfQty = mtfQty; }

    public int getAvailableQty() { return availableQty; }
    public void setAvailableQty(int availableQty) { this.availableQty = availableQty; }

    public int getCollateralQty() { return collateralQty; }
    public void setCollateralQty(int collateralQty) { this.collateralQty = collateralQty; }

    public BigDecimal getAvgCostPrice() { return avgCostPrice; }
    public void setAvgCostPrice(BigDecimal avgCostPrice) { this.avgCostPrice = avgCostPrice; }

    public BigDecimal getLastTradedPrice() { return lastTradedPrice; }
    public void setLastTradedPrice(BigDecimal lastTradedPrice) { this.lastTradedPrice = lastTradedPrice; }
}
