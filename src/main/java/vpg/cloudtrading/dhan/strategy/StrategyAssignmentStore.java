package vpg.cloudtrading.dhan.strategy;

import java.util.List;
import java.util.Optional;

/**
 * Interface for persisting and retrieving client-strategy assignments.
 * Supports multiple strategy assignments per client, keyed by clientId + strategyId.
 */
public interface StrategyAssignmentStore {

    void save(StrategyAssignment assignment);

    void delete(String clientId, String strategyId);

    Optional<StrategyAssignment> load(String clientId, String strategyId);

    List<StrategyAssignment> loadAll(String clientId);
}
