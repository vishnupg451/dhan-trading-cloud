package vpg.cloudtrading.dhan.model;

/**
 * Response model for registered IP information.
 */
public class RegisteredIpInfo {
    private String primaryIP;
    private String secondaryIP;
    private String modifyDatePrimary;
    private String modifyDateSecondary;

    // Getters and setters
    public String getPrimaryIP() { return primaryIP; }
    public void setPrimaryIP(String primaryIP) { this.primaryIP = primaryIP; }

    public String getSecondaryIP() { return secondaryIP; }
    public void setSecondaryIP(String secondaryIP) { this.secondaryIP = secondaryIP; }

    public String getModifyDatePrimary() { return modifyDatePrimary; }
    public void setModifyDatePrimary(String modifyDatePrimary) { this.modifyDatePrimary = modifyDatePrimary; }

    public String getModifyDateSecondary() { return modifyDateSecondary; }
    public void setModifyDateSecondary(String modifyDateSecondary) { this.modifyDateSecondary = modifyDateSecondary; }
}
