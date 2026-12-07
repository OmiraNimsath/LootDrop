package com.omiranimsath.lootdrop.web;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The heading of the generated API description. springdoc reads the controllers and writes the
 * rest: every path, parameter and response shape, at {@code /api/v3/api-docs}, with a page to
 * try them at {@code /api/swagger-ui.html}.
 */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

    @Bean
    OpenAPI lootDropApi() {
        return new OpenAPI().info(new Info()
                .title("LootDrop API")
                .description("""
                        Watch Steam games for price drops and see Epic's free games.

                        Sign in with a form POST to /api/auth/login (fields email and password). The
                        session lives in an HttpOnly cookie. Every POST, PATCH and DELETE also needs
                        the XSRF-TOKEN cookie's value in an X-XSRF-TOKEN header. Errors are RFC 9457
                        problem details with a machine-readable "code".""")
                .version("v1"));
    }
}
