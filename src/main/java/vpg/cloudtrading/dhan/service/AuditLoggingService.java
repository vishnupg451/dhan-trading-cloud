package vpg.cloudtrading.dhan.service;

import java.util.List;

import vpg.cloudtrading.dhan.model.AuditLog;

/**
 * Service interface for audit logging of configuration changes.
 * Audit logs are stored in S3, partitioned by client-id and date.
 *
 * Only configuration changes are audited (universe, client accounts, config parameters).
 * Order/trade events are NOT audited here — Dhan API is the source of truth for those.
 */
public interface AuditLoggingService {

    /**
     * Log an audit event and persist it to S3.
     *
     * @param auditLog the audit log entry to persist
     */
    void log(AuditLog auditLog);

    /**
     * Retrieve audit logs for a specific client on a given date (yyyy-MM-dd).
     *
     * @param clientId the client identifier
     * @param date     date string in yyyy-MM-dd format
     * @return list of audit log entries, empty if none found
     */
    List<AuditLog> getAuditLogs(String clientId, String date);

    /**
     * Convenience factory method to create and log an audit entry.
     */
    void log(String clientId, String action, String entityType, String entityId,
             String changeDescription, String oldValue, String newValue, String performedBy);
}
