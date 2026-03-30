package vpg.cloudtrading.dhan.model;

import java.util.HashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * Trading calendar with nested year/month/day structure.
 * 
 * JSON Structure:
 * {
 *   "2025": {
 *     "02": {
 *       "15": {
 *         "trading": true,
 *         "tokenRenewal": "07:00:00",
 *         "ec2Start": "09:00:00",
 *         "ec2Stop": "23:00:00"
 *       }
 *     }
 *   }
 * }
 */
public class TradingCalendar {
    
    @JsonIgnore
    private Map<String, Map<String, Map<String, DayConfig>>> calendar = new HashMap<>();
    
    // Constructors
    
    public TradingCalendar() {
    }
    
    /**
     * Get day configuration for a specific date.
     * 
     * @param year Year as string (e.g., "2025")
     * @param month Month as string with leading zero (e.g., "02" for February)
     * @param day Day as string with leading zero (e.g., "15")
     * @return DayConfig if exists, null otherwise
     */
    public DayConfig getDay(String year, String month, String day) {
        Map<String, Map<String, DayConfig>> yearMap = calendar.get(year);
        if (yearMap == null) {
            return null;
        }
        
        Map<String, DayConfig> monthMap = yearMap.get(month);
        if (monthMap == null) {
            return null;
        }
        
        return monthMap.get(day);
    }
    
    /**
     * Set day configuration for a specific date.
     * Creates nested maps if they don't exist.
     * 
     * @param year Year as string (e.g., "2025")
     * @param month Month as string with leading zero (e.g., "02")
     * @param day Day as string with leading zero (e.g., "15")
     * @param config Day configuration
     */
    public void setDay(String year, String month, String day, DayConfig config) {
        calendar.computeIfAbsent(year, k -> new HashMap<>())
                .computeIfAbsent(month, k -> new HashMap<>())
                .put(day, config);
    }
    
    /**
     * Check if a specific date exists in the calendar.
     * 
     * @param year Year as string
     * @param month Month as string with leading zero
     * @param day Day as string with leading zero
     * @return true if date exists, false otherwise
     */
    public boolean hasDay(String year, String month, String day) {
        return getDay(year, month, day) != null;
    }
    
    /**
     * Remove a specific date from the calendar.
     * 
     * @param year Year as string
     * @param month Month as string with leading zero
     * @param day Day as string with leading zero
     * @return true if date was removed, false if it didn't exist
     */
    public boolean removeDay(String year, String month, String day) {
        Map<String, Map<String, DayConfig>> yearMap = calendar.get(year);
        if (yearMap == null) {
            return false;
        }
        
        Map<String, DayConfig> monthMap = yearMap.get(month);
        if (monthMap == null) {
            return false;
        }
        
        return monthMap.remove(day) != null;
    }
    
    /**
     * Get the entire calendar structure.
     * Used for JSON serialization.
     */
    @JsonAnyGetter
    public Map<String, Map<String, Map<String, DayConfig>>> getCalendar() {
        return calendar;
    }
    
    /**
     * Set calendar data from JSON deserialization.
     * Handles dynamic year keys.
     */
    @JsonAnySetter
    public void setCalendarEntry(String year, Map<String, Map<String, DayConfig>> yearData) {
        calendar.put(year, yearData);
    }
    
    /**
     * Clear all calendar data.
     */
    public void clear() {
        calendar.clear();
    }
    
    /**
     * Get the number of years in the calendar.
     */
    @JsonIgnore
    public int getYearCount() {
        return calendar.size();
    }
    
    @Override
    public String toString() {
        return "TradingCalendar{" +
                "years=" + calendar.keySet() +
                ", totalDays=" + getTotalDayCount() +
                '}';
    }
    
    /**
     * Get total number of days configured in the calendar.
     */
    private int getTotalDayCount() {
        return calendar.values().stream()
                .mapToInt(yearMap -> yearMap.values().stream()
                        .mapToInt(Map::size)
                        .sum())
                .sum();
    }
}
