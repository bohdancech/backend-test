package org.example.backendtest.service;

import org.example.backendtest.model.Country;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CountryServiceTest {

    @Test
    void indexesCountriesByCca3() {
        CountryService service = new CountryService(List.of(
                new Country("CZE", List.of("AUT", "DEU")),
                new Country("AUT", List.of("CZE")),
                new Country("DEU", List.of("CZE")),
                new Country("ISL", null)
        ));

        assertThat(service.exists("CZE")).isTrue();
        assertThat(service.exists("ISL")).isTrue();
        assertThat(service.exists("XXX")).isFalse();
        assertThat(service.borders("CZE")).containsExactly("AUT", "DEU");
        assertThat(service.borders("ISL")).isEmpty();
        assertThat(service.borders("XXX")).isEmpty();
        assertThat(service.codes()).containsExactlyInAnyOrder("CZE", "AUT", "DEU", "ISL");
    }

    @Test
    void skipsCountriesWithoutCca3() {
        CountryService service = new CountryService(List.of(
                new Country(null, List.of("AAA")),
                new Country("AAA", List.of())
        ));

        assertThat(service.codes()).containsExactly("AAA");
    }

    @Test
    void dropsBorderReferencesToUnknownCountries() {
        CountryService service = new CountryService(List.of(
                new Country("AAA", List.of("BBB", "GHOST")),
                new Country("BBB", List.of("AAA"))
        ));

        assertThat(service.borders("AAA")).containsExactly("BBB");
    }

    @Test
    void exposesIntIndexedView() {
        CountryService service = new CountryService(List.of(
                new Country("AAA", List.of("BBB")),
                new Country("BBB", List.of("AAA"))
        ));

        int a = service.indexOf("AAA");
        int b = service.indexOf("BBB");

        assertThat(service.size()).isEqualTo(2);
        assertThat(a).isNotNegative();
        assertThat(b).isNotNegative();
        assertThat(a).isNotEqualTo(b);
        assertThat(service.indexOf("XXX")).isEqualTo(-1);
        assertThat(service.code(a)).isEqualTo("AAA");
        assertThat(service.neighbours(a)).containsExactly(b);
    }
}
