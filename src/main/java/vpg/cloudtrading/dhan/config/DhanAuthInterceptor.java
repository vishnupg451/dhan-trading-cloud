package vpg.cloudtrading.dhan.config;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import vpg.cloudtrading.dhan.context.AccountContext;

/**
 * Interceptor that adds Dhan API authentication headers to requests.
 * 
 * Retrieves the client context from AccountContext and adds the
 * dhanClientId and access-token headers to the request.
 */
public class DhanAuthInterceptor implements ClientHttpRequestInterceptor {

    private static final Logger logger = LoggerFactory.getLogger(DhanAuthInterceptor.class);

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {
        // Get the current account context from thread-local storage
        AccountContext context = AccountContext.getCurrentContext();
        
        if (context != null) {
            // Add Dhan API authentication headers
            request.getHeaders().set("dhanClientId", context.getClientId());
            request.getHeaders().set("access-token", context.getAccessToken());
            
            logger.debug("DhanAuthInterceptor: Added authentication headers for client {}", context.getClientId());
        } else {
            logger.warn("DhanAuthInterceptor: No account context found, authentication headers not added");
        }
        
        return execution.execute(request, body);
    }
}
