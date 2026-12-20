package com.kakum.lodge.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI lodgeOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Kakum Lodge Cabins API")
                .version("1.0.0")
                .description("""
                        API for managing Kakum Lodge cabins and bookings.

                        All error responses use the ApiError shape: timestamp, status, error, message, fields.

                        The retry-safe booking endpoint POST /api/cabins/{cabinId}/bookings requires an
                        Idempotency-Key header. Repeating an identical request with the same key replays the
                        original 201 Created response (same booking id and Location) without creating a
                        duplicate booking. Reusing a key with a different request returns 409 Conflict.
                        """));
    }
}
