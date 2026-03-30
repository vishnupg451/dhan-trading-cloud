package vpg.cloudtrading.dhan.strategy.ta4j;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Object;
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

/**
 * Persistence layer for StrategyDefinitions.
 * Routes small definitions (&lt; 4KB) to AWS Parameter Store and large ones to S3.
 * Load checks Parameter Store first, falls back to S3.
 */
@Component
public class StrategyDefinitionStore {

    private static final Logger logger = LoggerFactory.getLogger(StrategyDefinitionStore.class);

    private final SsmClient ssmClient;
    private final S3Client s3Client;
    private final ObjectMapper objectMapper;
    private final StrategyDefinitionStoreProperties properties;

    public StrategyDefinitionStore(SsmClient ssmClient, S3Client s3Client,
                                   ObjectMapper objectMapper,
                                   StrategyDefinitionStoreProperties properties) {
        this.ssmClient = ssmClient;
        this.s3Client = s3Client;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    /**
     * Serialize and persist a StrategyDefinition.
     * Routes to Parameter Store if JSON &lt; sizeLimit, otherwise S3.
     */
    public void save(StrategyDefinition definition) {
        try {
            String json = objectMapper.writeValueAsString(definition);
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            String strategyId = definition.strategyId();

            if (bytes.length < properties.getParameterStoreSizeLimit()) {
                saveToParameterStore(strategyId, json);
                // Remove from S3 if it was previously stored there (size may have changed)
                deleteFromS3Quietly(strategyId);
                logger.info("Saved strategy definition '{}' to Parameter Store ({} bytes)", strategyId, bytes.length);
            } else {
                saveToS3(strategyId, bytes);
                // Remove from Parameter Store if it was previously stored there
                deleteFromParameterStoreQuietly(strategyId);
                logger.info("Saved strategy definition '{}' to S3 ({} bytes)", strategyId, bytes.length);
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to save strategy definition: " + definition.strategyId(), e);
        }
    }

    /**
     * Load a StrategyDefinition by strategyId.
     * Checks Parameter Store first, falls back to S3.
     */
    public Optional<StrategyDefinition> load(String strategyId) {
        // Try Parameter Store first
        Optional<StrategyDefinition> fromSsm = loadFromParameterStore(strategyId);
        if (fromSsm.isPresent()) {
            return fromSsm;
        }
        // Fall back to S3
        return loadFromS3(strategyId);
    }

    /**
     * List all stored strategy definitions from both Parameter Store and S3.
     */
    public List<StrategyDefinitionSummary> listAll() {
        List<StrategyDefinitionSummary> summaries = new ArrayList<>();
        summaries.addAll(listFromParameterStore());
        summaries.addAll(listFromS3());
        return summaries;
    }

    /**
     * Delete a strategy definition from whichever store holds it.
     */
    public void delete(String strategyId) {
        boolean deletedFromSsm = deleteFromParameterStore(strategyId);
        boolean deletedFromS3 = deleteFromS3(strategyId);

        if (!deletedFromSsm && !deletedFromS3) {
            logger.warn("Strategy definition '{}' not found in any store", strategyId);
        } else {
            logger.info("Deleted strategy definition '{}'", strategyId);
        }
    }

    // --- Parameter Store operations ---

    private void saveToParameterStore(String strategyId, String json) {
        ssmClient.putParameter(PutParameterRequest.builder()
                .name(properties.parameterStorePath(strategyId))
                .value(json)
                .type(ParameterType.STRING)
                .overwrite(true)
                .build());
    }

    private Optional<StrategyDefinition> loadFromParameterStore(String strategyId) {
        try {
            GetParameterResponse response = ssmClient.getParameter(
                    GetParameterRequest.builder()
                            .name(properties.parameterStorePath(strategyId))
                            .build());
            String json = response.parameter().value();
            return Optional.of(objectMapper.readValue(json, StrategyDefinition.class));
        } catch (ParameterNotFoundException e) {
            return Optional.empty();
        } catch (Exception e) {
            logger.warn("Error loading strategy '{}' from Parameter Store: {}", strategyId, e.getMessage());
            return Optional.empty();
        }
    }

    private List<StrategyDefinitionSummary> listFromParameterStore() {
        List<StrategyDefinitionSummary> summaries = new ArrayList<>();
        try {
            GetParametersByPathResponse response = ssmClient.getParametersByPath(
                    GetParametersByPathRequest.builder()
                            .path(properties.getParameterStorePathPrefix())
                            .recursive(false)
                            .build());

            for (Parameter param : response.parameters()) {
                try {
                    StrategyDefinition def = objectMapper.readValue(param.value(), StrategyDefinition.class);
                    summaries.add(toSummary(def));
                } catch (Exception e) {
                    logger.warn("Failed to parse strategy definition from Parameter Store path '{}': {}",
                            param.name(), e.getMessage());
                }
            }
        } catch (Exception e) {
            logger.error("Failed to list strategy definitions from Parameter Store: {}", e.getMessage());
        }
        return summaries;
    }

    private boolean deleteFromParameterStore(String strategyId) {
        try {
            ssmClient.deleteParameter(DeleteParameterRequest.builder()
                    .name(properties.parameterStorePath(strategyId))
                    .build());
            return true;
        } catch (ParameterNotFoundException e) {
            return false;
        } catch (Exception e) {
            logger.warn("Error deleting strategy '{}' from Parameter Store: {}", strategyId, e.getMessage());
            return false;
        }
    }

    private void deleteFromParameterStoreQuietly(String strategyId) {
        try {
            ssmClient.deleteParameter(DeleteParameterRequest.builder()
                    .name(properties.parameterStorePath(strategyId))
                    .build());
        } catch (ParameterNotFoundException e) {
            // Expected — nothing to clean up
        } catch (Exception e) {
            logger.debug("Quiet delete from Parameter Store for '{}': {}", strategyId, e.getMessage());
        }
    }

    // --- S3 operations ---

    private void saveToS3(String strategyId, byte[] bytes) {
        s3Client.putObject(
                PutObjectRequest.builder()
                        .bucket(properties.getS3Bucket())
                        .key(properties.s3Key(strategyId))
                        .contentType("application/json")
                        .build(),
                RequestBody.fromBytes(bytes));
    }

    private Optional<StrategyDefinition> loadFromS3(String strategyId) {
        try {
            var response = s3Client.getObjectAsBytes(
                    GetObjectRequest.builder()
                            .bucket(properties.getS3Bucket())
                            .key(properties.s3Key(strategyId))
                            .build());
            String json = response.asUtf8String();
            return Optional.of(objectMapper.readValue(json, StrategyDefinition.class));
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (Exception e) {
            logger.warn("Error loading strategy '{}' from S3: {}", strategyId, e.getMessage());
            return Optional.empty();
        }
    }

    private List<StrategyDefinitionSummary> listFromS3() {
        List<StrategyDefinitionSummary> summaries = new ArrayList<>();
        try {
            ListObjectsV2Response response = s3Client.listObjectsV2(
                    ListObjectsV2Request.builder()
                            .bucket(properties.getS3Bucket())
                            .prefix(properties.getS3KeyPrefix() + "/")
                            .build());

            for (S3Object obj : response.contents()) {
                try {
                    var objBytes = s3Client.getObjectAsBytes(
                            GetObjectRequest.builder()
                                    .bucket(properties.getS3Bucket())
                                    .key(obj.key())
                                    .build());
                    StrategyDefinition def = objectMapper.readValue(objBytes.asUtf8String(), StrategyDefinition.class);
                    summaries.add(toSummary(def));
                } catch (Exception e) {
                    logger.warn("Failed to parse strategy definition from S3 key '{}': {}", obj.key(), e.getMessage());
                }
            }
        } catch (Exception e) {
            logger.error("Failed to list strategy definitions from S3: {}", e.getMessage());
        }
        return summaries;
    }

    private boolean deleteFromS3(String strategyId) {
        try {
            // Check existence first — S3 deleteObject doesn't throw on missing keys
            s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(properties.getS3Bucket())
                    .key(properties.s3Key(strategyId))
                    .build());
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(properties.getS3Bucket())
                    .key(properties.s3Key(strategyId))
                    .build());
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (Exception e) {
            logger.warn("Error deleting strategy '{}' from S3: {}", strategyId, e.getMessage());
            return false;
        }
    }

    private void deleteFromS3Quietly(String strategyId) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(properties.getS3Bucket())
                    .key(properties.s3Key(strategyId))
                    .build());
        } catch (Exception e) {
            logger.debug("Quiet delete from S3 for '{}': {}", strategyId, e.getMessage());
        }
    }

    private StrategyDefinitionSummary toSummary(StrategyDefinition def) {
        return new StrategyDefinitionSummary(
                def.strategyId(), def.strategyName(), def.description(),
                def.createdAt(), def.updatedAt());
    }
}
