package vpg.cloudtrading.dhan.service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;

import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;
import vpg.cloudtrading.dhan.config.S3LogUploadProperties;
import vpg.cloudtrading.dhan.model.AuditLog;

/**
 * S3-backed audit logging service for configuration changes.
 *
 * Stores each audit entry as a separate JSON file in S3 under:
 *   s3://{bucket}/audit-logs/{clientId}/{yyyy}/{MM}/{dd}/audit-{timestamp}.json
 *
 * Uses the same S3 bucket as log uploads (configurable via audit.s3.bucket).
 */
@Service
public class AuditLoggingServiceImpl implements AuditLoggingService {

    private static final Logger logger = LoggerFactory.getLogger(AuditLoggingServiceImpl.class);
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmssSSS");
    private static final DateTimeFormatter DATE_PATH_FORMAT = DateTimeFormatter.ofPattern("yyyy/MM/dd");
    private static final String AUDIT_PREFIX = "audit-logs";

    private final S3Client s3Client;
    private final ObjectMapper objectMapper;
    private final S3LogUploadProperties s3Properties;

    public AuditLoggingServiceImpl(S3Client s3Client,
                                   ObjectMapper objectMapper,
                                   S3LogUploadProperties s3Properties) {
        this.s3Client = s3Client;
        this.objectMapper = objectMapper;
        this.s3Properties = s3Properties;
        logger.info("Audit logging service initialized: bucket={}", s3Properties.getBucket());
    }

    @Override
    public void log(AuditLog auditLog) {
        try {
            if (auditLog.getTimestamp() == null) {
                auditLog.setTimestamp(LocalDateTime.now());
            }
            if (auditLog.getId() == null) {
                auditLog.setId(System.currentTimeMillis());
            }

            String clientId = auditLog.getClientId() != null ? auditLog.getClientId() : "global";
            String datePath = auditLog.getTimestamp().format(DATE_PATH_FORMAT);
            String timestamp = auditLog.getTimestamp().format(TIMESTAMP_FORMAT);
            String s3Key = String.format("%s/%s/%s/audit-%s.json", AUDIT_PREFIX, clientId, datePath, timestamp);

            String json = objectMapper.writeValueAsString(auditLog);
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);

            PutObjectRequest putRequest = PutObjectRequest.builder()
                    .bucket(s3Properties.getBucket())
                    .key(s3Key)
                    .contentType("application/json")
                    .build();

            s3Client.putObject(putRequest, RequestBody.fromBytes(bytes));
            logger.info("Audit log stored: action={}, clientId={}, entity={}, s3Key={}",
                    auditLog.getAction(), clientId, auditLog.getEntityId(), s3Key);
        } catch (S3Exception e) {
            logger.error("Failed to store audit log in S3: action={}, clientId={}, error={}",
                    auditLog.getAction(), auditLog.getClientId(), e.awsErrorDetails().errorMessage());
        } catch (Exception e) {
            logger.error("Failed to serialize audit log: action={}, clientId={}",
                    auditLog.getAction(), auditLog.getClientId(), e);
        }
    }

    @Override
    public void log(String clientId, String action, String entityType, String entityId,
                    String changeDescription, String oldValue, String newValue, String performedBy) {
        AuditLog entry = new AuditLog();
        entry.setClientId(clientId);
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setChangeDescription(changeDescription);
        entry.setOldValue(oldValue);
        entry.setNewValue(newValue);
        entry.setPerformedBy(performedBy);
        log(entry);
    }

    @Override
    public List<AuditLog> getAuditLogs(String clientId, String date) {
        List<AuditLog> logs = new ArrayList<>();
        try {
            // date expected as yyyy-MM-dd, convert to yyyy/MM/dd for S3 prefix
            String datePath = date.replace("-", "/");
            String prefix = String.format("%s/%s/%s/", AUDIT_PREFIX, clientId, datePath);

            ListObjectsV2Request listRequest = ListObjectsV2Request.builder()
                    .bucket(s3Properties.getBucket())
                    .prefix(prefix)
                    .build();

            ListObjectsV2Response listResponse = s3Client.listObjectsV2(listRequest);

            for (S3Object s3Object : listResponse.contents()) {
                try {
                    GetObjectRequest getRequest = GetObjectRequest.builder()
                            .bucket(s3Properties.getBucket())
                            .key(s3Object.key())
                            .build();

                    try (ResponseInputStream<GetObjectResponse> response = s3Client.getObject(getRequest)) {
                        AuditLog entry = objectMapper.readValue(response, AuditLog.class);
                        logs.add(entry);
                    }
                } catch (NoSuchKeyException e) {
                    logger.warn("Audit log file not found during read: key={}", s3Object.key());
                } catch (Exception e) {
                    logger.error("Failed to read audit log file: key={}", s3Object.key(), e);
                }
            }

            logger.debug("Retrieved {} audit logs for clientId={}, date={}", logs.size(), clientId, date);
        } catch (S3Exception e) {
            logger.error("Failed to list audit logs from S3: clientId={}, date={}, error={}",
                    clientId, date, e.awsErrorDetails().errorMessage());
        }
        return logs;
    }
}
