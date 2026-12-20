package com.kakum.lodge.controller;

import com.kakum.lodge.dto.CabinRequest;
import com.kakum.lodge.dto.CabinResponse;
import com.kakum.lodge.service.CabinService;
import com.kakum.lodge.web.GlobalExceptionHandler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@Tag(name = "Cabins", description = "Manage cabins")
@RestController
@RequestMapping("/api/cabins")
public class CabinController {

    private final CabinService service;

    public CabinController(CabinService service) { this.service = service; }

    @Operation(summary = "List cabins")
    @ApiResponse(responseCode = "200", description = "All cabins ordered by id",
            content = @Content(mediaType = "application/json",
                    array = @ArraySchema(schema = @Schema(implementation = CabinResponse.class))))
    @GetMapping
    public List<CabinResponse> list() { return service.list(); }

    @Operation(summary = "Fetch a cabin by id")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cabin found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = CabinResponse.class))),
            @ApiResponse(responseCode = "400", description = "Cabin id is not a number",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Cabin not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @GetMapping("/{id}")
    public CabinResponse get(@Parameter(description = "Cabin identifier", example = "1") @PathVariable Long id) {
        return service.get(id);
    }

    @Operation(summary = "Create a cabin")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Cabin created",
                    headers = @Header(name = "Location", description = "URI of the created cabin (/api/cabins/{id})"),
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = CabinResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid cabin input",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @PostMapping
    public ResponseEntity<CabinResponse> create(@Valid @RequestBody CabinRequest request) {
        CabinResponse created = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/cabins/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Update a cabin")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cabin updated",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = CabinResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid cabin input or non-numeric cabin id",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Cabin not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @PutMapping("/{id}")
    public CabinResponse update(@Parameter(description = "Cabin identifier", example = "1") @PathVariable Long id,
                                @Valid @RequestBody CabinRequest request) {
        return service.update(id, request);
    }

    @Operation(summary = "Delete a cabin")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Cabin deleted"),
            @ApiResponse(responseCode = "400", description = "Cabin id is not a number",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Cabin not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@Parameter(description = "Cabin identifier", example = "1") @PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
