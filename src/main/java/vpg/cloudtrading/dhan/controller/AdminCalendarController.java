package vpg.cloudtrading.dhan.controller;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vpg.cloudtrading.dhan.model.DayConfig;
import vpg.cloudtrading.dhan.model.TradingCalendar;
import vpg.cloudtrading.dhan.service.AuditLoggingService;
import vpg.cloudtrading.dhan.service.CalendarService;

/**
 * REST controller for managing the trading calendar.
 * Provides CRUD operations for calendar configuration.
 * 
 * All endpoints require admin authentication (HTTP Basic Auth).
 */
@RestController
@RequestMapping("/api/admin/calendar")
public class AdminCalendarController {
    
    private static final Logger logger = LoggerFactory.getLogger(AdminCalendarController.class);
    
    private final CalendarService calendarService;
    private final AuditLoggingService auditLoggingService;
    
    public AdminCalendarController(CalendarService calendarService, AuditLoggingService auditLoggingService) {
        this.calendarService = calendarService;
        this.auditLoggingService = auditLoggingService;
    }
    
    /**
     * GET /api/admin/calendar
     * Retrieve the entire trading calendar.
     * 
     * @return TradingCalendar object with all configured days
     */
    @GetMapping
    public ResponseEntity<TradingCalendar> getCalendar() {
        logger.info("GET /api/admin/calendar - Retrieving entire calendar");
        
        try {
            TradingCalendar calendar = calendarService.getCalendar();
            logger.info("Calendar retrieved successfully with {} years", calendar.getYearCount());
            return ResponseEntity.ok(calendar);
        } catch (Exception e) {
            logger.error("Error retrieving calendar", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    /**
     * GET /api/admin/calendar/{year}/{month}/{day}
     * Get configuration for a specific day.
     * 
     * @param year Year (e.g., 2025)
     * @param month Month (1-12)
     * @param day Day (1-31)
     * @return DayConfig if exists, 404 if not found
     */
    @GetMapping("/{year}/{month}/{day}")
    public ResponseEntity<DayConfig> getDay(
            @PathVariable int year,
            @PathVariable int month,
            @PathVariable int day) {
        
        logger.info("GET /api/admin/calendar/{}/{}/{} - Retrieving day config", year, month, day);
        
        // Validate date parameters
        if (!isValidDate(year, month, day)) {
            logger.warn("Invalid date parameters: year={}, month={}, day={}", year, month, day);
            return ResponseEntity.badRequest().build();
        }
        
        try {
            DayConfig config = calendarService.getDay(year, month, day);
            
            if (config == null) {
                logger.info("Day config not found for {}/{}/{}", year, month, day);
                return ResponseEntity.notFound().build();
            }
            
            logger.info("Day config retrieved successfully for {}/{}/{}", year, month, day);
            return ResponseEntity.ok(config);
        } catch (Exception e) {
            logger.error("Error retrieving day config for {}/{}/{}", year, month, day, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    /**
     * PUT /api/admin/calendar/{year}/{month}/{day}
     * Update configuration for a specific day.
     * Creates the day if it doesn't exist, updates if it does.
     * 
     * @param year Year (e.g., 2025)
     * @param month Month (1-12)
     * @param day Day (1-31)
     * @param config Day configuration to set
     * @return Updated DayConfig, or error response
     */
    @PutMapping("/{year}/{month}/{day}")
    public ResponseEntity<?> updateDay(
            @PathVariable int year,
            @PathVariable int month,
            @PathVariable int day,
            @RequestBody DayConfig config) {
        
        logger.info("PUT /api/admin/calendar/{}/{}/{} - Updating day config", year, month, day);
        
        // Validate date parameters
        if (!isValidDate(year, month, day)) {
            logger.warn("Invalid date parameters: year={}, month={}, day={}", year, month, day);
            return ResponseEntity.badRequest()
                    .body(createErrorResponse("Invalid date parameters"));
        }
        
        // Validate DayConfig
        try {
            config.validate();
        } catch (IllegalArgumentException e) {
            logger.warn("Invalid DayConfig: {}", e.getMessage());
            return ResponseEntity.badRequest()
                    .body(createErrorResponse(e.getMessage()));
        }
        
        // Update day
        try {
            DayConfig existingConfig = calendarService.getDay(year, month, day);
            calendarService.updateDay(year, month, day, config);
            logger.info("Day config updated successfully for {}/{}/{}", year, month, day);

            // Audit log: calendar config changed
            String dateKey = year + "/" + month + "/" + day;
            auditLoggingService.log("global", "CONFIG_PARAMETER_CHANGED",
                    "TRADING_CALENDAR", dateKey,
                    "Trading calendar day updated: " + dateKey,
                    existingConfig != null ? existingConfig.toString() : null,
                    config.toString(), "admin");

            return ResponseEntity.ok(config);
        } catch (IllegalArgumentException e) {
            logger.warn("Validation error updating day {}/{}/{}: {}", year, month, day, e.getMessage());
            return ResponseEntity.badRequest()
                    .body(createErrorResponse(e.getMessage()));
        } catch (Exception e) {
            logger.error("Error updating day config for {}/{}/{}", year, month, day, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(createErrorResponse("Internal server error"));
        }
    }
    
    /**
     * POST /api/admin/calendar/bulk
     * Bulk upload multiple days to the calendar.
     * Merges with existing calendar data.
     * 
     * @param request Bulk upload request with list of day entries
     * @return Success response with count of days uploaded
     */
    @PostMapping("/bulk")
    public ResponseEntity<?> bulkUpload(@RequestBody BulkUploadRequest request) {
        logger.info("POST /api/admin/calendar/bulk - Bulk uploading {} days", 
                request.getDays() != null ? request.getDays().size() : 0);
        
        // Validate request
        if (request.getDays() == null || request.getDays().isEmpty()) {
            logger.warn("Bulk upload request has no days");
            return ResponseEntity.badRequest()
                    .body(createErrorResponse("No days provided for bulk upload"));
        }
        
        // Validate all day entries
        for (BulkDayEntry entry : request.getDays()) {
            if (!isValidDate(entry.getYear(), entry.getMonth(), entry.getDay())) {
                logger.warn("Invalid date in bulk upload: {}/{}/{}", 
                        entry.getYear(), entry.getMonth(), entry.getDay());
                return ResponseEntity.badRequest()
                        .body(createErrorResponse("Invalid date: " + entry.getYear() + 
                                "/" + entry.getMonth() + "/" + entry.getDay()));
            }
            
            try {
                entry.getConfig().validate();
            } catch (IllegalArgumentException e) {
                logger.warn("Invalid DayConfig in bulk upload for {}/{}/{}: {}", 
                        entry.getYear(), entry.getMonth(), entry.getDay(), e.getMessage());
                return ResponseEntity.badRequest()
                        .body(createErrorResponse("Invalid config for " + entry.getYear() + 
                                "/" + entry.getMonth() + "/" + entry.getDay() + ": " + e.getMessage()));
            }
        }
        
        // Convert to CalendarService.DayEntry list
        List<CalendarService.DayEntry> dayEntries = request.getDays().stream()
                .map(entry -> new CalendarService.DayEntry(
                        entry.getYear(),
                        entry.getMonth(),
                        entry.getDay(),
                        entry.getConfig()))
                .toList();
        
        // Perform bulk upload
        try {
            calendarService.bulkUpload(dayEntries);
            logger.info("Bulk upload completed successfully for {} days", dayEntries.size());

            // Audit log: bulk calendar config changed
            String datesUploaded = dayEntries.stream()
                    .map(e -> e.getYear() + "/" + e.getMonth() + "/" + e.getDay())
                    .reduce((a, b) -> a + ", " + b)
                    .orElse("");
            auditLoggingService.log("global", "CONFIG_PARAMETER_CHANGED",
                    "TRADING_CALENDAR", "bulk-upload",
                    "Trading calendar bulk upload: " + dayEntries.size() + " days",
                    null, datesUploaded, "admin");

            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("daysUploaded", dayEntries.size());
            response.put("message", "Bulk upload completed successfully");
            
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            logger.warn("Validation error during bulk upload: {}", e.getMessage());
            return ResponseEntity.badRequest()
                    .body(createErrorResponse(e.getMessage()));
        } catch (Exception e) {
            logger.error("Error during bulk upload", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(createErrorResponse("Internal server error during bulk upload"));
        }
    }
    
    // Helper methods
    
    /**
     * Validate date parameters.
     * 
     * @param year Year (must be >= 2000 and <= 2100)
     * @param month Month (must be 1-12)
     * @param day Day (must be 1-31)
     * @return true if valid, false otherwise
     */
    private boolean isValidDate(int year, int month, int day) {
        if (year < 2000 || year > 2100) {
            return false;
        }
        if (month < 1 || month > 12) {
            return false;
        }
        if (day < 1 || day > 31) {
            return false;
        }
        return true;
    }
    
    /**
     * Create error response map.
     * 
     * @param message Error message
     * @return Map with error details
     */
    private Map<String, Object> createErrorResponse(String message) {
        Map<String, Object> error = new HashMap<>();
        error.put("success", false);
        error.put("error", message);
        return error;
    }
    
    // Request/Response DTOs
    
    /**
     * Request body for bulk upload endpoint.
     */
    public static class BulkUploadRequest {
        private List<BulkDayEntry> days;
        
        public List<BulkDayEntry> getDays() {
            return days;
        }
        
        public void setDays(List<BulkDayEntry> days) {
            this.days = days;
        }
    }
    
    /**
     * Single day entry for bulk upload.
     */
    public static class BulkDayEntry {
        private int year;
        private int month;
        private int day;
        private DayConfig config;
        
        public int getYear() {
            return year;
        }
        
        public void setYear(int year) {
            this.year = year;
        }
        
        public int getMonth() {
            return month;
        }
        
        public void setMonth(int month) {
            this.month = month;
        }
        
        public int getDay() {
            return day;
        }
        
        public void setDay(int day) {
            this.day = day;
        }
        
        public DayConfig getConfig() {
            return config;
        }
        
        public void setConfig(DayConfig config) {
            this.config = config;
        }
    }
}
