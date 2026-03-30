package vpg.cloudtrading.dhan.model;

import java.time.LocalDateTime;

/**
 * Model representing user profile and token validity information.
 */
public class UserProfile {
    private String clientId;
    private String name;
    private String email;
    private String mobileNumber;
    private LocalDateTime tokenValidity;
    private boolean tokenValid;

    // Getters and setters
    public String getClientId() { return clientId; }
    public void setClientId(String clientId) { this.clientId = clientId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getMobileNumber() { return mobileNumber; }
    public void setMobileNumber(String mobileNumber) { this.mobileNumber = mobileNumber; }

    public LocalDateTime getTokenValidity() { return tokenValidity; }
    public void setTokenValidity(LocalDateTime tokenValidity) { this.tokenValidity = tokenValidity; }

    public boolean isTokenValid() { return tokenValid; }
    public void setTokenValid(boolean tokenValid) { this.tokenValid = tokenValid; }
}
