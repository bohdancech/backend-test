package org.example.backendtest.service;

import org.example.backendtest.model.Country;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class RoutingServiceTest {

    private static RoutingService serviceWith(Country... countries) {
        return new RoutingService(new CountryService(List.of(countries)), true);
    }

    @Test
    void findsShortestPathAcrossBorders() {
        RoutingService service = serviceWith(
                new Country("CZE", List.of("AUT", "DEU", "POL", "SVK")),
                new Country("AUT", List.of("CZE", "ITA", "DEU", "SVK")),
                new Country("DEU", List.of("CZE", "AUT", "FRA")),
                new Country("ITA", List.of("AUT", "FRA")),
                new Country("FRA", List.of("DEU", "ITA")),
                new Country("POL", List.of("CZE")),
                new Country("SVK", List.of("CZE", "AUT"))
        );

        Optional<List<String>> route = service.findRoute("CZE", "ITA");

        assertThat(route).contains(List.of("CZE", "AUT", "ITA"));
    }

    @Test
    void returnsSingleHopWhenOriginEqualsDestination() {
        RoutingService service = serviceWith(new Country("CZE", List.of("AUT")));

        Optional<List<String>> route = service.findRoute("CZE", "CZE");

        assertThat(route).contains(List.of("CZE"));
    }

    @Test
    void returnsEmptyWhenOriginIsUnknown() {
        RoutingService service = serviceWith(new Country("CZE", List.of("AUT")));

        Optional<List<String>> route = service.findRoute("XXX", "CZE");

        assertThat(route).isEmpty();
    }

    @Test
    void returnsEmptyWhenDestinationIsUnknown() {
        RoutingService service = serviceWith(new Country("CZE", List.of("AUT")));

        Optional<List<String>> route = service.findRoute("CZE", "XXX");

        assertThat(route).isEmpty();
    }

    @Test
    void returnsEmptyForIslandWithoutBorders() {
        RoutingService service = serviceWith(
                new Country("ISL", List.of()),
                new Country("GBR", List.of()),
                new Country("FRA", List.of("DEU")),
                new Country("DEU", List.of("FRA"))
        );

        assertThat(service.findRoute("ISL", "FRA")).isEmpty();
        assertThat(service.findRoute("GBR", "ISL")).isEmpty();
    }

    @Test
    void returnsEmptyWhenGraphIsDisconnected() {
        RoutingService service = serviceWith(
                new Country("AAA", List.of("BBB")),
                new Country("BBB", List.of("AAA")),
                new Country("CCC", List.of("DDD")),
                new Country("DDD", List.of("CCC"))
        );

        assertThat(service.findRoute("AAA", "DDD")).isEmpty();
    }

    @Test
    void picksFewestBorderCrossings() {
        // A-B-C-D is length 3, A-E-D is length 2 → BFS must prefer the shorter.
        RoutingService service = serviceWith(
                new Country("A", List.of("B", "E")),
                new Country("B", List.of("A", "C")),
                new Country("C", List.of("B", "D")),
                new Country("D", List.of("C", "E")),
                new Country("E", List.of("A", "D"))
        );

        Optional<List<String>> route = service.findRoute("A", "D");

        assertThat(route).contains(List.of("A", "E", "D"));
    }

    @Test
    void cacheReusesBfsTreeForRepeatedOrigin() {
        // A — B — C ;  BFS from A traverses A, B, C → 3 calls to neighbours().
        // With cache enabled, the second request with the same origin must skip BFS entirely.
        CountryService countries = Mockito.spy(new CountryService(List.of(
                new Country("A", List.of("B")),
                new Country("B", List.of("A", "C")),
                new Country("C", List.of("B"))
        )));
        RoutingService service = new RoutingService(countries, true);

        assertThat(service.findRoute("A", "C")).contains(List.of("A", "B", "C"));
        assertThat(service.findRoute("A", "B")).contains(List.of("A", "B"));

        verify(countries, times(3)).neighbours(anyInt());
    }

    @Test
    void cacheDisabledRecomputesBfsTreeEveryRequest() {
        CountryService countries = Mockito.spy(new CountryService(List.of(
                new Country("A", List.of("B")),
                new Country("B", List.of("A", "C")),
                new Country("C", List.of("B"))
        )));
        RoutingService service = new RoutingService(countries, false);

        assertThat(service.findRoute("A", "C")).contains(List.of("A", "B", "C"));
        assertThat(service.findRoute("A", "B")).contains(List.of("A", "B"));

        // Each request runs a full BFS → 3 neighbours() calls per request → 6 total.
        verify(countries, times(6)).neighbours(anyInt());
    }

    @Test
    void cachedTreeStillReportsUnreachableDestinations() {
        // Two disconnected components — cache must not promote an unreachable node to reachable.
        CountryService countries = new CountryService(List.of(
                new Country("A", List.of("B")),
                new Country("B", List.of("A")),
                new Country("X", List.of("Y")),
                new Country("Y", List.of("X"))
        ));
        RoutingService service = new RoutingService(countries, true);

        assertThat(service.findRoute("A", "B")).contains(List.of("A", "B"));
        assertThat(service.findRoute("A", "X")).isEmpty();
        assertThat(service.findRoute("A", "Y")).isEmpty();
    }
}
