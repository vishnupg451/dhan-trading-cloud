package vpg.cloudtrading.dhan.model;

/**
 * Response model for IP registration operations.
 */
public class IpRegistrationResponse {
    private String message;
    private String status;

    // Getters and setters
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
