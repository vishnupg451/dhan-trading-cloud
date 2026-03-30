package vpg.cloudtrading.dhan.strategy;

import java.math.BigDecimal;

/**
 * Metrics for a trading strategy.
 */
public class StrategyMetrics {
    
    private int totalOrders;
    private int successfulOrders;
    private int failedOrders;
    private BigDecimal totalPnl;
    private BigDecimal sharpeRatio;
    private BigDecimal maxDrawdown;
    private long uptimeSeconds;
    
    public StrategyMetrics() {
        this.totalOrders = 0;
        this.successfulOrders = 0;
        this.failedOrders = 0;
        this.totalPnl = BigDecimal.ZERO;
        this.sharpeRatio = BigDecimal.ZERO;
        this.maxDrawdown = BigDecimal.ZERO;
        this.uptimeSeconds = 0;
    }
    
    public int getTotalOrders() {
        return totalOrders;
    }
    
    public void setTotalOrders(int totalOrders) {
        this.totalOrders = totalOrders;
    }
    
    public int getSuccessfulOrders() {
        return successfulOrders;
    }
    
    public void setSuccessfulOrders(int successfulOrders) {
        this.successfulOrders = successfulOrders;
    }
    
    public int getFailedOrders() {
        return failedOrders;
    }
    
    public void setFailedOrders(int failedOrders) {
        this.failedOrders = failedOrders;
    }
    
    public BigDecimal getTotalPnl() {
        return totalPnl;
    }
    
    public void setTotalPnl(BigDecimal totalPnl) {
        this.totalPnl = totalPnl;
    }
    
    public BigDecimal getSharpeRatio() {
        return sharpeRatio;
    }
    
    public void setSharpeRatio(BigDecimal sharpeRatio) {
        this.sharpeRatio = sharpeRatio;
    }
    
    public BigDecimal getMaxDrawdown() {
        return maxDrawdown;
    }
    
    public void setMaxDrawdown(BigDecimal maxDrawdown) {
        this.maxDrawdown = maxDrawdown;
    }
    
    public long getUptimeSeconds() {
        return uptimeSeconds;
    }
    
    public void setUptimeSeconds(long uptimeSeconds) {
        this.uptimeSeconds = uptimeSeconds;
    }
    
    /**
     * Calculate success rate as a percentage.
     * @return success rate (0-100)
     */
    public double getSuccessRate() {
        if (totalOrders == 0) {
            return 0.0;
        }
        return (successfulOrders * 100.0) / totalOrders;
    }
    
    /**
     * Increment total orders placed.
     */
    public void incrementOrdersPlaced() {
        this.totalOrders++;
    }
    
    /**
     * Set successful orders count and update total.
     */
    public void setOrdersSuccessful(int count) {
        this.successfulOrders = count;
    }
    
    /**
     * Set failed orders count and update total.
     */
    public void setOrdersFailed(int count) {
        this.failedOrders = count;
    }
}