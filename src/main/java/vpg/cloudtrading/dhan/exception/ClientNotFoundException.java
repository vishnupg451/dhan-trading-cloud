package vpg.cloudtrading.dhan.exception;

/**
 * Exception thrown when a client is not found in the registry.
 */
public class ClientNotFoundException extends RuntimeException {

    private final String clientId;

    public ClientNotFoundException(String clientId) {
        super("Client not found: " + clientId);
        this.clientId = clientId;
    }

    public String getClientId() {
        return clientId;
    }
}