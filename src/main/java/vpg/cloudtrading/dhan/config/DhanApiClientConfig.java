package vpg.cloudtrading.dhan.config;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.Arrays;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import io.github.resilience4j.ratelimiter.RateLimiter;
import vpg.cloudtrading.dhan.client.DhanApiClient;
import vpg.cloudtrading.dhan.client.DhanApiClientImpl;

/**
 * Configuration for Dhan API RestTemplate with IPv6 proxy support.
 * 
 * Uses Egress-Only Internet Gateway for IPv6 outbound traffic (free, no NAT Gateway costs).
 * The EC2 instance has an IPv6 address assigned from the VPC IPv6 CIDR block.
 * 
 * All outbound traffic to Dhan API uses IPv6 through the Egress-Only Internet Gateway.
 */
@Configuration
public class DhanApiClientConfig {

    @Value("${dhan.api.base-url}")
    private String apiBaseUrl;

    @Value("${dhan.api.retry.max-attempts:3}")
    private int maxAttempts;

    @Value("${dhan.api.proxy.host:}")
    private String proxyHost;

    @Value("${dhan.api.proxy.port:0}")
    private int proxyPort;

    /**
     * Create DhanApiClient bean.
     * 
     * @return configured DhanApiClient implementation
     */
    @Bean
    public DhanApiClient dhanApiClient(RestTemplate dhanRestTemplate,
                                       RateLimiter dhanOrderRateLimiter,
                                       RateLimiter dhanDataRateLimiter) {
        return new DhanApiClientImpl(dhanRestTemplate, apiBaseUrl, maxAttempts,
                                     dhanOrderRateLimiter, dhanDataRateLimiter);
    }

    /**
     * Create RestTemplate bean with IPv6 proxy configuration.
     * 
     * If proxy settings are provided, configures SimpleClientHttpRequestFactory
     * with Proxy settings. Otherwise, uses default HTTP connection settings.
     * 
     * Adds DhanAuthInterceptor and LoggingInterceptor for authentication and logging.
     * 
     * @return configured RestTemplate bean
     */
    @Bean
    public RestTemplate dhanRestTemplate() {
        RestTemplate restTemplate = new RestTemplate(createRequestFactory());
        
        // Add interceptors for authentication and logging
        restTemplate.setInterceptors(Arrays.asList(
            new DhanAuthInterceptor(),
            new LoggingInterceptor()
        ));
        
        return restTemplate;
    }

    /**
     * Create ClientHttpRequestFactory with optional proxy configuration.
     * 
     * If proxy host and port are configured, creates a factory with HTTP proxy.
     * For IPv6, the proxy should be configured to route through the Egress-Only
     * Internet Gateway.
     * 
     * @return configured ClientHttpRequestFactory
     */
    private ClientHttpRequestFactory createRequestFactory() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        
        // Configure proxy if proxy settings are provided
        if (proxyHost != null && !proxyHost.isEmpty() && proxyPort > 0) {
            Proxy proxy = new Proxy(Proxy.Type.HTTP,
                new InetSocketAddress(proxyHost, proxyPort));
            factory.setProxy(proxy);
        }
        
        return factory;
    }
}
