package vpg.cloudtrading.dhan.model;

/**
 * Response model for token renewal.
 */
public class TokenRenewalResponse {
    private String newToken;
    private boolean success;
    private String message;

    // Getters and setters
    public String getNewToken() { return newToken; }
    public void setNewToken(String newToken) { this.newToken = newToken; }

    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
