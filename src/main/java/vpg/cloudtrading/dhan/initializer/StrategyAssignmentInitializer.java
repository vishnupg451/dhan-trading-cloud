package vpg.cloudtrading.dhan.initializer;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import vpg.cloudtrading.dhan.controller.StrategyController;
import vpg.cloudtrading.dhan.model.ClientConfig;
import vpg.cloudtrading.dhan.service.ClientRegistryService;
import vpg.cloudtrading.dhan.strategy.StrategyAssignment;
import vpg.cloudtrading.dhan.strategy.StrategyAssignmentStore;
import vpg.cloudtrading.dhan.strategy.StrategyRegistry;

/**
 * Restores persisted strategy assignments on application startup.
 * Runs after accounts and strategy definitions are initialized.
 */
@Component
@Order(4)
public class StrategyAssignmentInitializer implements CommandLineRunner {

    private static final Logger logger = LoggerFactory.getLogger(StrategyAssignmentInitializer.class);

    private final StrategyAssignmentStore assignmentStore;
    private final StrategyController strategyController;
    private final ClientRegistryService clientRegistryService;
    private final StrategyRegistry strategyRegistry;

    public StrategyAssignmentInitializer(StrategyAssignmentStore assignmentStore,
                                          StrategyController strategyController,
                                          ClientRegistryService clientRegistryService,
                                          StrategyRegistry strategyRegistry) {
        this.assignmentStore = assignmentStore;
        this.strategyController = strategyController;
        this.clientRegistryService = clientRegistryService;
        this.strategyRegistry = strategyRegistry;
    }

    @Override
    public void run(String... args) {
        logger.info("Restoring persisted strategy assignments...");

        List<ClientConfig> clients;
        try {
            clients = clientRegistryService.getAllClients();
        } catch (Exception e) {
            logger.error("Failed to retrieve clients from registry, skipping assignment restore", e);
            return;
        }

        int restored = 0;
        int skipped = 0;
        int failed = 0;

        for (ClientConfig client : clients) {
            if (!client.isEnabled()) {
                continue;
            }

            String clientId = client.getClientId();

            List<StrategyAssignment> assignments;
            try {
                assignments = assignmentStore.loadAll(clientId);
            } catch (Exception e) {
                logger.error("Failed to load assignments for client {}, skipping", clientId, e);
                failed++;
                continue;
            }

            for (StrategyAssignment sa : assignments) {
                try {
                    if (!strategyRegistry.isRegistered(sa.strategyId())) {
                        logger.warn("Persisted strategy '{}' for client {} is not registered, skipping",
                                sa.strategyId(), clientId);
                        skipped++;
                        continue;
                    }

                    strategyController.assignStrategyProgrammatically(
                            clientId, sa.strategyId(), sa.universe(), sa.parameters());
                    strategyController.startStrategy(clientId, sa.strategyId());
                    restored++;
                    logger.info("Restored and started strategy '{}' for client {}", sa.strategyId(), clientId);

                } catch (Exception e) {
                    logger.error("Failed to restore strategy '{}' for client {}", sa.strategyId(), clientId, e);
                    failed++;
                }
            }
        }

        logger.info("Strategy assignment restore complete: {} restored, {} skipped (unregistered), {} failed",
                restored, skipped, failed);
    }
}
