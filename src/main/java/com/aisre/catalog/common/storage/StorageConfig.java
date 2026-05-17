package com.aisre.catalog.common.storage;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers {@link StorageProperties} and declares the {@link FileStorage} bean. Using a dedicated
 * {@code @Configuration} class (rather than {@code @EnableConfigurationProperties} on the
 * implementation itself) ensures the properties binding completes before the bean is constructed.
 */
@Configuration
@EnableConfigurationProperties(StorageProperties.class)
public class StorageConfig {

  @Bean
  public FileStorage fileStorage(StorageProperties properties) {
    return new LocalFileStorage(properties);
  }
}
