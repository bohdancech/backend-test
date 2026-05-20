package org.example.backendtest.controller;

import org.example.backendtest.service.RoutingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RoutingController.class)
@Import({RoutingControllerTest.MockedRoutingServiceConfig.class, GlobalExceptionHandler.class})
// One test below deliberately triggers GlobalExceptionHandler's safety-net log;
// silencing the logger here keeps the test report clean without changing prod behaviour.
@TestPropertySource(properties = "logging.level.org.example.backendtest.controller.GlobalExceptionHandler=OFF")
class RoutingControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    RoutingService routingService;

    @BeforeEach
    void resetMock() {
        Mockito.reset(routingService);
    }

    @Test
    void returnsRouteAsJson() throws Exception {
        when(routingService.findRoute(eq("CZE"), eq("ITA")))
                .thenReturn(Optional.of(List.of("CZE", "AUT", "ITA")));

        mockMvc.perform(get("/routing/CZE/ITA"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"route\":[\"CZE\",\"AUT\",\"ITA\"]}"))
                .andExpect(jsonPath("$.route[0]").value("CZE"))
                .andExpect(jsonPath("$.route[2]").value("ITA"));
    }

    @Test
    void returnsBadRequestWhenNoRouteExists() throws Exception {
        when(routingService.findRoute(eq("ISL"), eq("CZE"))).thenReturn(Optional.empty());

        mockMvc.perform(get("/routing/ISL/CZE"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void lowercaseCodesAreNotNormalisedAndReturnBadRequest() throws Exception {
        when(routingService.findRoute(eq("cze"), eq("ita"))).thenReturn(Optional.empty());

        mockMvc.perform(get("/routing/cze/ita"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unexpectedExceptionIsHandledAsInternalServerError() throws Exception {
        when(routingService.findRoute(any(), any()))
                .thenThrow(new RuntimeException("boom"));

        mockMvc.perform(get("/routing/CZE/ITA"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred."));
    }

    @Test
    void missingStaticResourceReturns404NotInternalError() throws Exception {
        // Regression: /favicon.ico must yield 404 (handled by inherited ResponseEntityExceptionHandler),
        // not 500 from the catch-all Exception handler.
        mockMvc.perform(get("/favicon.ico"))
                .andExpect(status().isNotFound());
    }

    @TestConfiguration
    static class MockedRoutingServiceConfig {
        @Bean
        RoutingService routingService() {
            return mock(RoutingService.class);
        }
    }
}
