package vpg.cloudtrading.dhan.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import software.amazon.awssdk.services.ssm.SsmClient;
import software.amazon.awssdk.services.ssm.model.GetParameterRequest;
import software.amazon.awssdk.services.ssm.model.GetParameterResponse;
import software.amazon.awssdk.services.ssm.model.ParameterNotFoundException;
import software.amazon.awssdk.services.ssm.model.ParameterType;
import software.amazon.awssdk.services.ssm.model.PutParameterRequest;
import vpg.cloudtrading.dhan.model.DayConfig;
import vpg.cloudtrading.dhan.model.TradingCalendar;

/**
 * Implementation of CalendarService using AWS Parameter Store.
 * 
 * Stores the trading calendar at: /dhan-trading/global/trading-calendar
 */
@Service
public class CalendarServiceImpl implements CalendarService {
    
    private static final Logger logger = LoggerFactory.getLogger(CalendarServiceImpl.class);
    
    private static final String CALENDAR_PARAMETER_PATH = "/dhan-trading/global/trading-calendar";
    
    private final SsmClient ssmClient;
    private final ObjectMapper objectMapper;
    
    public CalendarServiceImpl(SsmClient ssmClient, ObjectMapper objectMapper) {
        this.ssmClient = ssmClient;
        this.objectMapper = objectMapper;
    }
    
    @Override
    public TradingCalendar getCalendar() {
        try {
            GetParameterRequest request = GetParameterRequest.builder()
                    .name(CALENDAR_PARAMETER_PATH)
                    .build();
            
            GetParameterResponse response = ssmClient.getParameter(request);
            String calendarJson = response.parameter().value();
            
            if (calendarJson == null || calendarJson.trim().isEmpty() || calendarJson.equals("{}")) {
                logger.info("Trading calendar is empty, returning new calendar");
                return new TradingCalendar();
            }
            
            TradingCalendar calendar = objectMapper.readValue(calendarJson, TradingCalendar.class);
            logger.debug("Retrieved trading calendar with {} years", calendar.getYearCount());
            return calendar;
            
        } catch (ParameterNotFoundException e) {
            logger.info("Trading calendar not found in Parameter Store, returning empty calendar");
            return new TradingCalendar();
        } catch (JsonProcessingException e) {
            logger.error("Failed to parse trading calendar JSON", e);
            throw new RuntimeException("Failed to parse trading calendar", e);
        } catch (Exception e) {
            logger.error("Failed to retrieve trading calendar from Parameter Store", e);
            throw new RuntimeException("Failed to retrieve trading calendar", e);
        }
    }
    
    @Override
    public DayConfig getDay(int year, int month, int day) {
        TradingCalendar calendar = getCalendar();
        String yearStr = String.valueOf(year);
        String monthStr = String.format("%02d", month);
        String dayStr = String.format("%02d", day);
        
        return calendar.getDay(yearStr, monthStr, dayStr);
    }
    
    @Override
    public void updateDay(int year, int month, int day, DayConfig config) {
        // Validate the config
        validateDayConfig(config);
        
        // Get current calendar
        TradingCalendar calendar = getCalendar();
        
        // Update the specific day
        String yearStr = String.valueOf(year);
        String monthStr = String.format("%02d", month);
        String dayStr = String.format("%02d", day);
        
        calendar.setDay(yearStr, monthStr, dayStr, config);
        
        // Save back to Parameter Store
        saveCalendar(calendar);
        
        logger.info("Updated trading calendar for {}-{}-{}", year, month, day);
    }
    
    @Override
    public void bulkUpload(List<DayEntry> days) {
        if (days == null || days.isEmpty()) {
            throw new IllegalArgumentException("Days list cannot be null or empty");
        }
        
        // Validate all configs first
        for (DayEntry entry : days) {
            validateDayConfig(entry.getConfig());
        }
        
        // Get current calendar
        TradingCalendar calendar = getCalendar();
        
        // Update all days
        for (DayEntry entry : days) {
            String yearStr = String.valueOf(entry.getYear());
            String monthStr = String.format("%02d", entry.getMonth());
            String dayStr = String.format("%02d", entry.getDay());
            
            calendar.setDay(yearStr, monthStr, dayStr, entry.getConfig());
        }
        
        // Save back to Parameter Store
        saveCalendar(calendar);
        
        logger.info("Bulk uploaded {} days to trading calendar", days.size());
    }
    
    @Override
    public void validateDayConfig(DayConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("DayConfig cannot be null");
        }
        
        // Use the validation method from DayConfig
        config.validate();
    }
    
    @Override
    public boolean deleteDay(int year, int month, int day) {
        // Get current calendar
        TradingCalendar calendar = getCalendar();
        
        // Remove the specific day
        String yearStr = String.valueOf(year);
        String monthStr = String.format("%02d", month);
        String dayStr = String.format("%02d", day);
        
        boolean removed = calendar.removeDay(yearStr, monthStr, dayStr);
        
        if (removed) {
            // Save back to Parameter Store
            saveCalendar(calendar);
            logger.info("Deleted trading calendar entry for {}-{}-{}", year, month, day);
        } else {
            logger.debug("No trading calendar entry found for {}-{}-{}", year, month, day);
        }
        
        return removed;
    }
    
    /**
     * Save the trading calendar to Parameter Store.
     * 
     * @param calendar TradingCalendar to save
     */
    private void saveCalendar(TradingCalendar calendar) {
        try {
            String calendarJson = objectMapper.writeValueAsString(calendar);
            
            PutParameterRequest request = PutParameterRequest.builder()
                    .name(CALENDAR_PARAMETER_PATH)
                    .value(calendarJson)
                    .type(ParameterType.STRING)
                    .overwrite(true)
                    .description("Trading calendar with scheduled times for token renewal and EC2 operations")
                    .build();
            
            ssmClient.putParameter(request);
            logger.debug("Saved trading calendar to Parameter Store");
            
        } catch (JsonProcessingException e) {
            logger.error("Failed to serialize trading calendar to JSON", e);
            throw new RuntimeException("Failed to serialize trading calendar", e);
        } catch (Exception e) {
            logger.error("Failed to save trading calendar to Parameter Store", e);
            throw new RuntimeException("Failed to save trading calendar", e);
        }
    }
}
