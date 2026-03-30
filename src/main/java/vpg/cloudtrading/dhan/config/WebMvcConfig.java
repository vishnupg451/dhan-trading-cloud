package vpg.cloudtrading.dhan.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import vpg.cloudtrading.dhan.filter.ClientContextInterceptor;

/**
 * WebMvc configuration for adding interceptors.
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final ClientContextInterceptor clientContextInterceptor;

    @Autowired
    public WebMvcConfig(ClientContextInterceptor clientContextInterceptor) {
        this.clientContextInterceptor = clientContextInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(clientContextInterceptor)
            .addPathPatterns("/api/monitor/**");
    }
}
