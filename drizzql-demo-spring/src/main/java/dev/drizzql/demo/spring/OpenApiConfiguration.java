package dev.drizzql.demo.spring;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class OpenApiConfiguration {
    @Bean
    public OpenAPI drizzqlOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Drizzql Spring Demo API")
                        .version("0.1.0")
                        .description("Tenant-scoped project, task, assignee, and membership reads "
                                + "powered by Drizzql."));
    }

    @Bean
    public WebMvcConfigurer documentationRoutes() {
        return new WebMvcConfigurer() {
            @Override
            public void addViewControllers(ViewControllerRegistry registry) {
                registry.addRedirectViewController("/scalar", "/scalar/index.html");
                registry.addRedirectViewController("/scalar/", "/scalar/index.html");
                registry.addRedirectViewController("/docs", "/scalar/index.html");
            }
        };
    }
}
