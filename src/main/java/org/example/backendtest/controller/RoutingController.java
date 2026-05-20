package org.example.backendtest.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.backendtest.model.RouteResponse;
import org.example.backendtest.service.RoutingService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/routing")
@Tag(name = "Routing", description = "Land route calculation between countries")
public class RoutingController {

    private final RoutingService routingService;

    public RoutingController(RoutingService routingService) {
        this.routingService = routingService;
    }

    @Operation(
            summary = "Calculate land route between two countries",
            description = "Returns the shortest sequence of border crossings between two countries identified by their ISO 3166-1 alpha-3 (cca3) codes. Codes are case-sensitive and must be uppercase (e.g. CZE, ITA)."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "A land route exists.",
                    content = @Content(
                            schema = @Schema(implementation = RouteResponse.class),
                            examples = @ExampleObject(value = "{\"route\":[\"CZE\",\"AUT\",\"ITA\"]}")
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "No land route exists, or one of the country codes is unknown.",
                    content = @Content
            )
    })
    @GetMapping("/{origin}/{destination}")
    public ResponseEntity<RouteResponse> route(
            @Parameter(description = "Origin country cca3 code (uppercase, ISO 3166-1 alpha-3)", example = "CZE")
            @PathVariable String origin,
            @Parameter(description = "Destination country cca3 code (uppercase, ISO 3166-1 alpha-3)", example = "ITA")
            @PathVariable String destination) {
        return routingService.findRoute(origin, destination)
                .<ResponseEntity<RouteResponse>>map(route -> ResponseEntity.ok(new RouteResponse(route)))
                .orElseGet(() -> ResponseEntity.badRequest().build());
    }
}
