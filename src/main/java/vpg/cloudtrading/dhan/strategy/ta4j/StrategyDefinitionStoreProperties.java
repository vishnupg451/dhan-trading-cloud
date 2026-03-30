package vpg.cloudtrading.dhan.strategy.ta4j;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.GetParameterRequest;

/**
 * Externalized configuration for StrategyDefinitionStore.
 * Controls Parameter Store paths, S3 bucket/prefix, and size routing threshold.
 */
@Component
@ConfigurationProperties(prefix = "strategy-definition-store")
public class StrategyDefinitionStoreProperties {

    private static final Logger log = LoggerFactory.getLogger(StrategyDefinitionStoreProperties.class);
    private static final String S3_BUCKET_PARAM = "/dhan-trading/global/s3-bucket-name";

    private final SsmClient ssmClient;

    private String parameterStorePathPrefix = "/trading/strategy-definitions";
    private String s3Bucket = "trading-data";
    private String s3KeyPrefix = "strategy-definitions";
    private int parameterStoreSizeLimit = 4096;

    public StrategyDefinitionStoreProperties(SsmClient ssmClient) {
        this.ssmClient = ssmClient;
    }

    @PostConstruct
    public void resolveBucketFromParameterStore() {
        try {
            var response = ssmClient.getParameter(
                    GetParameterRequest.builder()
                            .name(S3_BUCKET_PARAM)
                            .build());
            String paramValue = response.parameter().value();
            if (paramValue != null && !paramValue.isBlank()) {
                this.s3Bucket = paramValue;
                log.info("Strategy store S3 bucket resolved from Parameter Store: {}", s3Bucket);
            }
        } catch (Exception e) {
            log.warn("Could not read S3 bucket from Parameter Store ({}), using default: {}. Reason: {}",
                    S3_BUCKET_PARAM, s3Bucket, e.getMessage());
        }
    }

    public String getParameterStorePathPrefix() {
        return parameterStorePathPrefix;
    }

    public void setParameterStorePathPrefix(String parameterStorePathPrefix) {
        this.parameterStorePathPrefix = parameterStorePathPrefix;
    }

    public String getS3Bucket() {
        return s3Bucket;
    }

    public void setS3Bucket(String s3Bucket) {
        this.s3Bucket = s3Bucket;
    }

    public String getS3KeyPrefix() {
        return s3KeyPrefix;
    }

    public void setS3KeyPrefix(String s3KeyPrefix) {
        this.s3KeyPrefix = s3KeyPrefix;
    }

    public int getParameterStoreSizeLimit() {
        return parameterStoreSizeLimit;
    }

    public void setParameterStoreSizeLimit(int parameterStoreSizeLimit) {
        this.parameterStoreSizeLimit = parameterStoreSizeLimit;
    }

    /** Full Parameter Store path for a given strategyId. */
    public String parameterStorePath(String strategyId) {
        return parameterStorePathPrefix + "/" + strategyId;
    }

    /** Full S3 object key for a given strategyId. */
    public String s3Key(String strategyId) {
        return s3KeyPrefix + "/" + strategyId + ".json";
    }
}

