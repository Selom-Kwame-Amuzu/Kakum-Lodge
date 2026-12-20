package com.kakum.lodge.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI lodgeOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Kakum Lodge Cabins API")
                .version("1.0.0")
                .description("""
                        API for managing Kakum Lodge cabins and bookings.

                        All error responses use the ApiError shape: timestamp, status, error, message,
                        fields. This includes framework-generated errors such as 405 Method Not Allowed,
                        415 Unsupported Media Type, 406 Not Acceptable, and 404 for an unknown route.

                        The retry-safe booking endpoint POST /api/cabins/{cabinId}/bookings requires an
                        Idempotency-Key header containing a canonical UUID. Repeating an identical
                        request with the same key replays the original 201 Created response (same
                        booking id and body) without creating a duplicate booking. Reusing a key with a
                        different request returns 409 Conflict, and replaying a key whose booking has
                        since been deleted also returns 409 Conflict. A stay or quote may cover at most
                        the configured maximum number of nights (90 by default, set via
                        booking.max-stay-nights).

                        Booking history is append-only and readable at GET /api/bookings/{id}/history.
                        """));
    }

    /**
     * Documents the framework-level error responses that {@code GlobalExceptionHandler}
     * renders as ApiError on every operation.
     */
    @Bean
    @Order(Ordered.LOWEST_PRECEDENCE)
    public OpenApiCustomizer frameworkErrorResponsesCustomizer() {
        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }
            for (PathItem pathItem : openApi.getPaths().values()) {
                for (Operation operation : pathItem.readOperations()) {
                    addErrorResponse(operation, "405", "Method not allowed");
                    addErrorResponse(operation, "406", "Not acceptable");
                    if (operation.getRequestBody() != null) {
                        addErrorResponse(operation, "415", "Unsupported media type");
                    }
                }
            }
        };
    }

    private static void addErrorResponse(Operation operation, String status, String description) {
        if (operation.getResponses() == null || operation.getResponses().containsKey(status)) {
            return;
        }
        ApiResponse response = new ApiResponse()
                .description(description)
                .content(new Content().addMediaType("application/json",
                        new MediaType().schema(new Schema<>().$ref("#/components/schemas/ApiError"))));
        operation.getResponses().addApiResponse(status, response);
    }
}
