package vpg.cloudtrading.dhan.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Interceptor that logs Dhan API requests and responses for audit purposes.
 * 
 * Logs request method, URL, headers (with sensitive values masked), and response status code.
 */
public class LoggingInterceptor implements ClientHttpRequestInterceptor {

    private static final Logger logger = LoggerFactory.getLogger(LoggingInterceptor.class);
    private static final Set<String> SENSITIVE_HEADERS = Set.of("access-token", "authorization");

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {
        long startTime = System.currentTimeMillis();
        
        logger.debug("Dhan API Request: {} {}", request.getMethod(), request.getURI());
        logger.debug("Request Headers: {}", maskHeaders(request.getHeaders()));
        
        // Log body only if it's not empty and not too large
        if (body.length > 0 && body.length < 1000) {
            try {
                String bodyString = new String(body, StandardCharsets.UTF_8);
                logger.debug("Request Body: {}", bodyString);
            } catch (Exception e) {
                logger.debug("Request Body: (binary data)");
            }
        }
        
        ClientHttpResponse response = execution.execute(request, body);
        
        long latency = System.currentTimeMillis() - startTime;
        logger.debug("Dhan API Response: {} {} ({} ms)", 
            response.getStatusCode(), 
            response.getStatusText(),
            latency);
        
        return response;
    }

    /**
     * Masks sensitive header values (access-token, authorization) for safe logging.
     */
    private Map<String, List<String>> maskHeaders(HttpHeaders headers) {
        Map<String, List<String>> masked = new LinkedHashMap<>();
        headers.forEach((name, values) -> {
            if (SENSITIVE_HEADERS.contains(name.toLowerCase())) {
                masked.put(name, List.of("***"));
            } else {
                masked.put(name, values);
            }
        });
        return masked;
    }
}
