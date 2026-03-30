package vpg.cloudtrading.dhan.model;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Model representing fund limits and margin information from Dhan API.
 */
public class FundLimit {
    @JsonProperty("dhanClientId")
    private String dhanClientId;
    
    @JsonProperty("availabelBalance")
    private BigDecimal availableBalance;
    
    @JsonProperty("sodLimit")
    private BigDecimal sodLimit;
    
    @JsonProperty("collateralAmount")
    private BigDecimal collateralAmount;
    
    @JsonProperty("receiveableAmount")
    private BigDecimal receiveableAmount;
    
    @JsonProperty("utilizedAmount")
    private BigDecimal utilizedAmount;
    
    @JsonProperty("blockedPayoutAmount")
    private BigDecimal blockedPayoutAmount;
    
    @JsonProperty("withdrawableBalance")
    private BigDecimal withdrawableBalance;

    // Getters and setters
    public String getDhanClientId() { return dhanClientId; }
    public void setDhanClientId(String dhanClientId) { this.dhanClientId = dhanClientId; }

    public BigDecimal getAvailableBalance() { return availableBalance; }
    public void setAvailableBalance(BigDecimal availableBalance) { this.availableBalance = availableBalance; }

    public BigDecimal getSodLimit() { return sodLimit; }
    public void setSodLimit(BigDecimal sodLimit) { this.sodLimit = sodLimit; }

    public BigDecimal getCollateralAmount() { return collateralAmount; }
    public void setCollateralAmount(BigDecimal collateralAmount) { this.collateralAmount = collateralAmount; }

    public BigDecimal getReceiveableAmount() { return receiveableAmount; }
    public void setReceiveableAmount(BigDecimal receiveableAmount) { this.receiveableAmount = receiveableAmount; }

    public BigDecimal getUtilizedAmount() { return utilizedAmount; }
    public void setUtilizedAmount(BigDecimal utilizedAmount) { this.utilizedAmount = utilizedAmount; }

    public BigDecimal getBlockedPayoutAmount() { return blockedPayoutAmount; }
    public void setBlockedPayoutAmount(BigDecimal blockedPayoutAmount) { this.blockedPayoutAmount = blockedPayoutAmount; }

    public BigDecimal getWithdrawableBalance() { return withdrawableBalance; }
    public void setWithdrawableBalance(BigDecimal withdrawableBalance) { this.withdrawableBalance = withdrawableBalance; }
}
