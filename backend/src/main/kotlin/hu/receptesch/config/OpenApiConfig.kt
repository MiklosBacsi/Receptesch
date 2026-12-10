package hu.receptesch.config

import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Info
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class OpenApiConfig {

    @Bean
    fun recepteschOpenApi(): OpenAPI =
        OpenAPI().info(
            Info()
                .title("Receptesch API")
                .version("0.1.0")
                .description(
                    "REST API for the Receptesch recipe book application. " +
                        "Uses HTTP session cookies (JSESSIONID) with SPA CSRF protection (XSRF-TOKEN / X-XSRF-TOKEN).",
                ),
        )
}
