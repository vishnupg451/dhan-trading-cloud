package vpg.cloudtrading.dhan.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.GetParameterRequest;
import software.amazon.awssdk.services.ssm.model.GetParameterResponse;

/**
 * Configuration properties for S3 log upload.
 * Bucket name is resolved from Parameter Store at /dhan-trading/global/s3-bucket-name
 * with fallback to the configured default.
 */
@Component
@ConfigurationProperties(prefix = "s3-log-upload")
public class S3LogUploadProperties {

    private static final Logger logger = LoggerFactory.getLogger(S3LogUploadProperties.class);
    private static final String S3_BUCKET_PARAM = "/dhan-trading/global/s3-bucket-name";

    private final SsmClient ssmClient;

    private boolean enabled = true;
    private String bucket = "trading-data";
    private String prefix = "logs";
    private int uploadIntervalMinutes = 10;
    private boolean deleteAfterUpload = true;

    public S3LogUploadProperties(SsmClient ssmClient) {
        this.ssmClient = ssmClient;
    }

    @PostConstruct
    public void resolveBucketFromParameterStore() {
        try {
            GetParameterResponse response = ssmClient.getParameter(
                    GetParameterRequest.builder()
                            .name(S3_BUCKET_PARAM)
                            .build());
            String paramValue = response.parameter().value();
            if (paramValue != null && !paramValue.isBlank()) {
                this.bucket = paramValue;
                logger.info("S3 bucket resolved from Parameter Store: {}", bucket);
            }
        } catch (Exception e) {
            logger.warn("Could not read S3 bucket from Parameter Store ({}), using default: {}. Reason: {}",
                    S3_BUCKET_PARAM, bucket, e.getMessage());
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getBucket() {
        return bucket;
    }

    public void setBucket(String bucket) {
        this.bucket = bucket;
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public int getUploadIntervalMinutes() {
        return uploadIntervalMinutes;
    }

    public void setUploadIntervalMinutes(int uploadIntervalMinutes) {
        this.uploadIntervalMinutes = uploadIntervalMinutes;
    }

    public boolean isDeleteAfterUpload() {
        return deleteAfterUpload;
    }

    public void setDeleteAfterUpload(boolean deleteAfterUpload) {
        this.deleteAfterUpload = deleteAfterUpload;
    }
}
