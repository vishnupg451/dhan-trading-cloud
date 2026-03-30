package vpg.cloudtrading.dhan.service;

import java.util.List;

import vpg.cloudtrading.dhan.model.DayConfig;
import vpg.cloudtrading.dhan.model.TradingCalendar;

/**
 * Service for managing the trading calendar in Parameter Store.
 * 
 * The trading calendar defines which days are trading days and the scheduled times
 * for token renewal, EC2 start, and EC2 stop operations.
 * 
 * Calendar is stored at: /dhan-trading/global/trading-calendar
 */
public interface CalendarService {
    
    /**
     * Get the entire trading calendar from Parameter Store.
     * 
     * @return TradingCalendar object, or empty calendar if not found
     */
    TradingCalendar getCalendar();
    
    /**
     * Get configuration for a specific day.
     * 
     * @param year Year as integer (e.g., 2025)
     * @param month Month as integer (1-12)
     * @param day Day as integer (1-31)
     * @return DayConfig if exists, null otherwise
     */
    DayConfig getDay(int year, int month, int day);
    
    /**
     * Update configuration for a specific day.
     * Creates the day if it doesn't exist, updates if it does.
     * 
     * @param year Year as integer (e.g., 2025)
     * @param month Month as integer (1-12)
     * @param day Day as integer (1-31)
     * @param config Day configuration to set
     * @throws IllegalArgumentException if config validation fails
     */
    void updateDay(int year, int month, int day, DayConfig config);
    
    /**
     * Bulk upload multiple days to the calendar.
     * Merges with existing calendar data.
     * 
     * @param days List of day entries to upload
     * @throws IllegalArgumentException if any day config validation fails
     */
    void bulkUpload(List<DayEntry> days);
    
    /**
     * Validate a DayConfig object.
     * 
     * @param config DayConfig to validate
     * @throws IllegalArgumentException if validation fails
     */
    void validateDayConfig(DayConfig config);
    
    /**
     * Delete a specific day from the calendar.
     * 
     * @param year Year as integer
     * @param month Month as integer (1-12)
     * @param day Day as integer (1-31)
     * @return true if day was deleted, false if it didn't exist
     */
    boolean deleteDay(int year, int month, int day);
    
    /**
     * Represents a single day entry for bulk upload.
     */
    class DayEntry {
        private final int year;
        private final int month;
        private final int day;
        private final DayConfig config;
        
        public DayEntry(int year, int month, int day, DayConfig config) {
            this.year = year;
            this.month = month;
            this.day = day;
            this.config = config;
        }
        
        public int getYear() {
            return year;
        }
        
        public int getMonth() {
            return month;
        }
        
        public int getDay() {
            return day;
        }
        
        public DayConfig getConfig() {
            return config;
        }
    }
}
