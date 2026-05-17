package com.aisre.catalog.common.async;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Bounded executor for {@code @Async} work. Sizes are deliberately small for the POC; the decorator
 * copies MDC so each task carries the originating request's correlation context.
 */
@Configuration
@EnableAsync
public class AsyncConfig {

  @Bean
  public ThreadPoolTaskExecutor taskExecutor(MdcTaskDecorator decorator) {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(4);
    executor.setMaxPoolSize(8);
    executor.setQueueCapacity(100);
    executor.setThreadNamePrefix("catalog-async-");
    executor.setTaskDecorator(decorator);
    executor.initialize();
    return executor;
  }

  @Bean
  public MdcTaskDecorator mdcTaskDecorator() {
    return new MdcTaskDecorator();
  }
}
