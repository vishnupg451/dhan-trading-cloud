package vpg.cloudtrading.dhan.model;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * Represents a Dhan client account configuration.
 * This model stores metadata about a configured client account in the system.
 *
 * Storage: AWS Parameter Store at /dhan-trading/prod/{client-id}/
 *
 * Fields stored in Parameter Store:
 * - access-token (SecureString)
 * - name (String)
 * - enabled (boolean)
 * - added-at (ISO-8601 timestamp)
 * - pin (SecureString, 6 digits)
 * - totp-secret (SecureString, Base32 encoded)
 * - token-expiry (ISO-8601 timestamp)
 */
public class ClientConfig {

    private String clientId;
    private String name;
    private String accessToken;
    private boolean enabled;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime addedAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime lastActiveAt;
    private AccountStatus status;

    private java.util.List<String> exchangeSegments;
    private java.util.Set<String> universe;

    // New fields for automated token renewal
    private String pin;
    private String totpSecret;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss[.SSS]")
    private LocalDateTime tokenExpiry;

    public ClientConfig() {
    }

    public ClientConfig(String clientId, String name, String accessToken, boolean enabled, LocalDateTime addedAt) {
        this.clientId = clientId;
        this.name = name;
        this.accessToken = accessToken;
        this.enabled = enabled;
        this.addedAt = addedAt;
        this.status = AccountStatus.INACTIVE;
        this.exchangeSegments = java.util.Collections.emptyList();
        this.universe = java.util.Collections.emptySet();
    }

    // Getters and Setters

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public void setAccessToken(String accessToken) {
        this.accessToken = accessToken;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public LocalDateTime getAddedAt() {
        return addedAt;
    }

    public void setAddedAt(LocalDateTime addedAt) {
        this.addedAt = addedAt;
    }

    public LocalDateTime getLastActiveAt() {
        return lastActiveAt;
    }

    public void setLastActiveAt(LocalDateTime lastActiveAt) {
        this.lastActiveAt = lastActiveAt;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public void setStatus(AccountStatus status) {
        this.status = status;
    }

    public java.util.List<String> getExchangeSegments() {
        return exchangeSegments;
    }

    public void setExchangeSegments(java.util.List<String> exchangeSegments) {
        this.exchangeSegments = exchangeSegments;
    }

    public java.util.Set<String> getUniverse() {
        return universe;
    }

    public void setUniverse(java.util.Set<String> universe) {
        this.universe = universe;
    }

    public String getPin() {
        return pin;
    }

    public void setPin(String pin) {
        this.pin = pin;
    }

    public String getTotpSecret() {
        return totpSecret;
    }

    public void setTotpSecret(String totpSecret) {
        this.totpSecret = totpSecret;
    }

    public LocalDateTime getTokenExpiry() {
        return tokenExpiry;
    }

    public void setTokenExpiry(LocalDateTime tokenExpiry) {
        this.tokenExpiry = tokenExpiry;
    }

    @Override
    public String toString() {
        return "ClientConfig{" +
                "clientId='" + clientId + '\'' +
                ", name='" + name + '\'' +
                ", enabled=" + enabled +
                ", addedAt=" + addedAt +
                ", lastActiveAt=" + lastActiveAt +
                ", status=" + status +
                ", exchangeSegments=" + exchangeSegments +
                ", universe=" + universe +
                ", tokenExpiry=" + tokenExpiry +
                '}';
    }
}

