package vpg.cloudtrading.dhan.service;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import jakarta.annotation.PreDestroy;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import vpg.cloudtrading.dhan.config.S3LogUploadProperties;

/**
 * Scheduled service that uploads rolled/compressed log files to S3.
 * 
 * Scans the log directory for .gz files (rolled by Logback) and uploads them
 * to S3 under a date-partitioned prefix. Successfully uploaded files are
 * deleted from local disk to free space.
 * 
 * Upload interval is configurable (default: every 10 minutes).
 * Only active when s3-log-upload.enabled=true.
 */
@Service
@ConditionalOnProperty(name = "s3-log-upload.enabled", havingValue = "true", matchIfMissing = true)
public class S3LogUploadService {

    private static final Logger logger = LoggerFactory.getLogger(S3LogUploadService.class);
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final S3Client s3Client;
    private final S3LogUploadProperties properties;
    private final Path logDirectory;

    public S3LogUploadService(S3Client s3Client,
                              S3LogUploadProperties properties,
                              @Value("${logging.dir:/opt/trading-app/logs}") String logDir) {
        this.s3Client = s3Client;
        this.properties = properties;
        this.logDirectory = Paths.get(logDir);
        logger.info("S3 log upload initialized: bucket={}, prefix={}, interval={}min, logDir={}",
                properties.getBucket(), properties.getPrefix(),
                properties.getUploadIntervalMinutes(), logDir);
    }

    /**
     * Scheduled task that uploads rolled log files to S3.
     * Runs at a fixed rate configured by s3-log-upload.upload-interval-minutes.
     * 
     * Only uploads .gz files (rolled/compressed by Logback).
     * Active log files (trading-app.log, trading-app-error.log) are skipped.
     */
    @Scheduled(fixedRateString = "${s3-log-upload.upload-interval-minutes:10}",
               timeUnit = java.util.concurrent.TimeUnit.MINUTES,
               initialDelayString = "${s3-log-upload.upload-interval-minutes:10}")
    public void uploadLogs() {
        if (!Files.isDirectory(logDirectory)) {
            logger.warn("Log directory does not exist: {}", logDirectory);
            return;
        }

        List<Path> filesToUpload = findRolledLogFiles();
        if (filesToUpload.isEmpty()) {
            logger.debug("No rolled log files to upload");
            return;
        }

        logger.info("Found {} rolled log file(s) to upload", filesToUpload.size());
        int successCount = 0;
        int failCount = 0;

        for (Path file : filesToUpload) {
            try {
                uploadFile(file);
                successCount++;
                if (properties.isDeleteAfterUpload()) {
                    Files.deleteIfExists(file);
                    logger.debug("Deleted local file after upload: {}", file.getFileName());
                }
            } catch (S3Exception e) {
                failCount++;
                logger.error("Failed to upload log file to S3: file={}, error={}",
                        file.getFileName(), e.awsErrorDetails().errorMessage());
            } catch (IOException e) {
                failCount++;
                logger.error("IO error processing log file: file={}", file.getFileName(), e);
            }
        }

        logger.info("S3 log upload complete: uploaded={}, failed={}", successCount, failCount);
    }

    /**
     * Upload remaining log files on shutdown for completeness.
     */
    @PreDestroy
    public void onShutdown() {
        logger.info("Application shutting down - uploading remaining log files");
        uploadLogs();
    }

    private List<Path> findRolledLogFiles() {
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(logDirectory, "*.gz")) {
            for (Path entry : stream) {
                if (Files.isRegularFile(entry) && Files.size(entry) > 0) {
                    files.add(entry);
                }
            }
        } catch (IOException e) {
            logger.error("Error scanning log directory for rolled files: {}", logDirectory, e);
        }
        return files;
    }

    private void uploadFile(Path file) {
        String today = LocalDate.now().format(DATE_FORMAT);
        String s3Key = String.format("%s/%s/%s", properties.getPrefix(), today, file.getFileName());

        PutObjectRequest putRequest = PutObjectRequest.builder()
                .bucket(properties.getBucket())
                .key(s3Key)
                .contentType("application/gzip")
                .build();

        s3Client.putObject(putRequest, RequestBody.fromFile(file));
        logger.debug("Uploaded log file to S3: s3://{}/{}", properties.getBucket(), s3Key);
    }
}
