package vpg.cloudtrading.dhan.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import vpg.cloudtrading.dhan.context.AccountContext;
import vpg.cloudtrading.dhan.service.AccountManager;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Interceptor that sets the account context for Dhan API requests based on the clientId path variable.
 * 
 * This interceptor extracts the clientId from the request path and sets it in the AccountContext
 * thread-local storage so that the DhanAuthInterceptor can use it for authentication.
 */
@Component
public class ClientContextInterceptor implements HandlerInterceptor {

    private static final Logger logger = LoggerFactory.getLogger(ClientContextInterceptor.class);

    private final AccountManager accountManager;

    public ClientContextInterceptor(AccountManager accountManager) {
        this.accountManager = accountManager;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String clientId = extractClientIdFromPath(request);
        
        if (clientId != null) {
            vpg.cloudtrading.dhan.model.AccountContext accountContext = accountManager.getAccountContext(clientId);
            
            if (accountContext != null) {
                AccountContext.setCurrentContext(accountContext.getClientId(), accountContext.getAccessToken());
                logger.debug("Set account context for client: {}", clientId);
            } else {
                logger.warn("No account context found for client: {}", clientId);
            }
        }
        
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) throws Exception {
        // Clear the thread-local context after request completion
        AccountContext.clearContext();
    }

    private String extractClientIdFromPath(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        
        // Extract clientId from /api/monitor/{clientId}/orders
        if (servletPath.startsWith("/api/monitor/")) {
            String[] parts = servletPath.split("/");
            if (parts.length >= 4) {
                return parts[3]; // clientId is at index 3: /api/monitor/{clientId}/...
            }
        }
        
        return null;
    }
}
