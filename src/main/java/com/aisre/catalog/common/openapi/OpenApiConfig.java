package com.aisre.catalog.common.openapi;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

  @Bean
  public OpenAPI catalogIngestionOpenApi(BuildProperties buildProperties) {
    String description =
        buildProperties.get("description") != null ? buildProperties.get("description") : "";
    return new OpenAPI()
        .info(
            new Info()
                .title(buildProperties.getName())
                .version(buildProperties.getVersion())
                .description(description));
  }
}
