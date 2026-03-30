package vpg.cloudtrading.dhan.model;

import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Configuration for a specific trading day.
 * Defines whether trading is active and the scheduled times for various operations.
 */
public class DayConfig {
    
    /**
     * ISO 8601 time format pattern (HH:MM:SS)
     */
    private static final Pattern TIME_PATTERN = Pattern.compile("^([01]\\d|2[0-3]):([0-5]\\d):([0-5]\\d)$");
    
    /**
     * Whether this is a trading day
     */
    @JsonProperty("trading")
    private Boolean trading;
    
    /**
     * Time for token renewal in ISO 8601 format (HH:MM:SS)
     * Example: "07:00:00" for 7:00 AM IST
     */
    @JsonProperty("tokenRenewal")
    private String tokenRenewal;
    
    /**
     * Time for EC2 instance start in ISO 8601 format (HH:MM:SS)
     * Example: "09:00:00" for 9:00 AM IST
     */
    @JsonProperty("ec2Start")
    private String ec2Start;
    
    /**
     * Time for EC2 instance stop in ISO 8601 format (HH:MM:SS)
     * Example: "23:00:00" for 11:00 PM IST
     */
    @JsonProperty("ec2Stop")
    private String ec2Stop;
    
    // Constructors
    
    public DayConfig() {
    }
    
    public DayConfig(Boolean trading, String tokenRenewal, String ec2Start, String ec2Stop) {
        this.trading = trading;
        this.tokenRenewal = tokenRenewal;
        this.ec2Start = ec2Start;
        this.ec2Stop = ec2Stop;
    }
    
    // Validation methods
    
    /**
     * Validate the DayConfig fields.
     * 
     * @throws IllegalArgumentException if validation fails
     */
    public void validate() {
        if (trading == null) {
            throw new IllegalArgumentException("trading field is required");
        }
        
        if (tokenRenewal != null && !isValidTimeFormat(tokenRenewal)) {
            throw new IllegalArgumentException("tokenRenewal must be in ISO 8601 time format (HH:MM:SS)");
        }
        
        if (ec2Start != null && !isValidTimeFormat(ec2Start)) {
            throw new IllegalArgumentException("ec2Start must be in ISO 8601 time format (HH:MM:SS)");
        }
        
        if (ec2Stop != null && !isValidTimeFormat(ec2Stop)) {
            throw new IllegalArgumentException("ec2Stop must be in ISO 8601 time format (HH:MM:SS)");
        }
    }
    
    /**
     * Check if a time string is in valid ISO 8601 format (HH:MM:SS).
     * 
     * @param time Time string to validate
     * @return true if valid, false otherwise
     */
    public static boolean isValidTimeFormat(String time) {
        if (time == null || time.isEmpty()) {
            return false;
        }
        return TIME_PATTERN.matcher(time).matches();
    }
    
    // Getters and Setters
    
    public Boolean getTrading() {
        return trading;
    }
    
    public void setTrading(Boolean trading) {
        this.trading = trading;
    }
    
    public String getTokenRenewal() {
        return tokenRenewal;
    }
    
    public void setTokenRenewal(String tokenRenewal) {
        this.tokenRenewal = tokenRenewal;
    }
    
    public String getEc2Start() {
        return ec2Start;
    }
    
    public void setEc2Start(String ec2Start) {
        this.ec2Start = ec2Start;
    }
    
    public String getEc2Stop() {
        return ec2Stop;
    }
    
    public void setEc2Stop(String ec2Stop) {
        this.ec2Stop = ec2Stop;
    }
    
    @Override
    public String toString() {
        return "DayConfig{" +
                "trading=" + trading +
                ", tokenRenewal='" + tokenRenewal + '\'' +
                ", ec2Start='" + ec2Start + '\'' +
                ", ec2Stop='" + ec2Stop + '\'' +
                '}';
    }
}
