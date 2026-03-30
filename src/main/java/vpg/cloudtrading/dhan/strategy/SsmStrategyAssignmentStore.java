package vpg.cloudtrading.dhan.strategy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;

import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.DeleteParameterRequest;
import software.amazon.awssdk.services.ssm.model.GetParameterRequest;
import software.amazon.awssdk.services.ssm.model.GetParameterResponse;
import software.amazon.awssdk.services.ssm.model.GetParametersByPathRequest;
import software.amazon.awssdk.services.ssm.model.GetParametersByPathResponse;
import software.amazon.awssdk.services.ssm.model.Parameter;
import software.amazon.awssdk.services.ssm.model.ParameterNotFoundException;
import software.amazon.awssdk.services.ssm.model.ParameterType;
import software.amazon.awssdk.services.ssm.model.PutParameterRequest;
import vpg.cloudtrading.dhan.config.ParameterStoreProperties;

/**
 * AWS Parameter Store implementation of {@link StrategyAssignmentStore}.
 * Persists strategy assignments as JSON at {prefix}/{clientId}/strategies/{strategyId}.
 */
@Component
public class SsmStrategyAssignmentStore implements StrategyAssignmentStore {

    private static final Logger logger = LoggerFactory.getLogger(SsmStrategyAssignmentStore.class);

    private final SsmClient ssmClient;
    private final ObjectMapper objectMapper;
    private final ParameterStoreProperties properties;

    public SsmStrategyAssignmentStore(SsmClient ssmClient, ObjectMapper objectMapper,
                                      ParameterStoreProperties properties) {
        this.ssmClient = ssmClient;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @Override
    public void save(StrategyAssignment assignment) {
        try {
            String json = objectMapper.writeValueAsString(assignment);
            ssmClient.putParameter(PutParameterRequest.builder()
                    .name(buildPath(assignment.clientId(), assignment.strategyId()))
                    .value(json)
                    .type(ParameterType.STRING)
                    .overwrite(true)
                    .build());
        } catch (Exception e) {
            throw new RuntimeException("Failed to save strategy assignment for client " + assignment.clientId(), e);
        }
    }

    @Override
    public void delete(String clientId, String strategyId) {
        try {
            ssmClient.deleteParameter(DeleteParameterRequest.builder()
                    .name(buildPath(clientId, strategyId))
                    .build());
        } catch (ParameterNotFoundException e) {
            logger.debug("No persisted assignment to delete for client {} strategy {}", clientId, strategyId);
        } catch (Exception e) {
            throw new RuntimeException(
                    "Failed to delete strategy assignment for client " + clientId + " strategy " + strategyId, e);
        }
    }

    @Override
    public Optional<StrategyAssignment> load(String clientId, String strategyId) {
        try {
            GetParameterResponse response = ssmClient.getParameter(
                    GetParameterRequest.builder()
                            .name(buildPath(clientId, strategyId))
                            .build());
            String json = response.parameter().value();
            return Optional.of(objectMapper.readValue(json, StrategyAssignment.class));
        } catch (ParameterNotFoundException e) {
            logger.debug("No persisted assignment found for client {} strategy {}", clientId, strategyId);
            return Optional.empty();
        } catch (Exception e) {
            logger.warn("Error loading strategy assignment for client {} strategy {}: {}",
                    clientId, strategyId, e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public List<StrategyAssignment> loadAll(String clientId) {
        try {
            String pathPrefix = properties.getPrefix() + "/" + clientId + "/strategies/";
            GetParametersByPathResponse response = ssmClient.getParametersByPath(
                    GetParametersByPathRequest.builder()
                            .path(pathPrefix)
                            .recursive(false)
                            .build());

            List<StrategyAssignment> assignments = new ArrayList<>();
            for (Parameter param : response.parameters()) {
                try {
                    assignments.add(objectMapper.readValue(param.value(), StrategyAssignment.class));
                } catch (Exception e) {
                    logger.warn("Failed to parse strategy assignment at {}: {}", param.name(), e.getMessage());
                }
            }
            return assignments;
        } catch (Exception e) {
            logger.warn("Failed to load assignments for client {}: {}", clientId, e.getMessage());
            return Collections.emptyList();
        }
    }

    String buildPath(String clientId, String strategyId) {
        return properties.getPrefix() + "/" + clientId + "/strategies/" + strategyId;
    }
}
