package vpg.cloudtrading.dhan.initializer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import vpg.cloudtrading.dhan.service.AccountManager;
import vpg.cloudtrading.dhan.service.ClientRegistryService;

/**
 * Initializes all enabled client accounts on application startup.
 */
@Component
public class AccountInitializer implements CommandLineRunner {

    private static final Logger logger = LoggerFactory.getLogger(AccountInitializer.class);

    private final AccountManager accountManager;
    private final ClientRegistryService clientRegistryService;

    public AccountInitializer(AccountManager accountManager, ClientRegistryService clientRegistryService) {
        this.accountManager = accountManager;
        this.clientRegistryService = clientRegistryService;
    }

    @Override
    public void run(String... args) throws Exception {
        logger.info("Initializing enabled client accounts on startup...");

        try {
            var clients = clientRegistryService.getAllClients();
            int initialized = 0;

            for (var client : clients) {
                if (client.isEnabled()) {
                    try {
                        accountManager.initializeAccount(client.getClientId());
                        initialized++;
                        logger.info("Initialized account for client: {}", client.getClientId());
                    } catch (Exception e) {
                        logger.error("Failed to initialize account for client: {}", client.getClientId(), e);
                    }
                }
            }

            logger.info("Account initialization complete. Initialized {} of {} enabled clients.", initialized, clients.size());

        } catch (Exception e) {
            logger.error("Failed to initialize accounts on startup", e);
        }
    }
}
