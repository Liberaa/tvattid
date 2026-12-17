package se.tvattid.api;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;

import org.springframework.context.annotation.Configuration;

/** Interactive API docs at /api-docs (Swagger UI). */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "Tvättid API", version = "v1",
                description = "Boka och avboka pass i föreningens tvättstugor. Logga in med e-post och lösenord."),
        security = @SecurityRequirement(name = "konto"))
@SecurityScheme(name = "konto", type = SecuritySchemeType.HTTP, scheme = "basic")
class OpenApiConfig {
}
