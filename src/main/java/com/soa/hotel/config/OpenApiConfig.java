package com.soa.hotel.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI hotelOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Hotel Service Résilient")
                        .description("Microservice de réservation d'hôtel avec gestion des exceptions, concurrence et pannes.")
                        .version("1.0.0"));
    }
}
