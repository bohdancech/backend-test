package org.example.backendtest.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.backendtest.model.Country;
import org.example.backendtest.service.CountryService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.List;

@Configuration
public class CountryDataConfig {

    /**
     * Loads country data once at startup. The data source serves the payload as
     * {@code text/plain}, so we fetch the raw body and parse it with Jackson
     * directly rather than relying on content-type-driven HttpMessageConverters.
     */
    @Bean
    public CountryService countryService(@Value("${countries.data.url}") String dataUrl,
                                         ObjectMapper objectMapper) {
        String body = RestClient.create()
                .get()
                .uri(dataUrl)
                .retrieve()
                .body(String.class);
        if (body == null || body.isBlank()) {
            throw new IllegalStateException("Empty response from " + dataUrl);
        }
        List<Country> countries;
        try {
            countries = objectMapper.readValue(body, new TypeReference<>() {});
        } catch (IOException e) {
            throw new IllegalStateException("Failed to parse country data from " + dataUrl, e);
        }
        if (countries.isEmpty()) {
            throw new IllegalStateException("No country data loaded from " + dataUrl);
        }
        return new CountryService(countries);
    }
}
