package com.aisre.catalog.common.correlation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.aisre.catalog.common.health.HealthController;
import com.aisre.catalog.common.logging.LogFields;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * Wires the CorrelationIdFilter into a standalone MockMvc against HealthController and verifies the
 * end-to-end shape required by T-003 AC#1: a request emits one structured log event whose MDC
 * carries {@code correlationId}, {@code operation}, and {@code eventType}. The static {@code
 * service} / {@code environment} / {@code version} fields are encoder-level concerns and are
 * exercised separately by the logback config.
 */
class CorrelationIdFilterRequestFlowTest {

  private Logger filterLogger;
  private ListAppender<ILoggingEvent> appender;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    filterLogger = (Logger) LoggerFactory.getLogger(CorrelationIdFilter.class);
    appender = new ListAppender<>();
    appender.start();
    filterLogger.addAppender(appender);

    mockMvc =
        MockMvcBuilders.standaloneSetup(new HealthController())
            .addFilters(new CorrelationIdFilter())
            .build();
  }

  @AfterEach
  void tearDown() {
    filterLogger.detachAppender(appender);
  }

  @Test
  void requestEmitsStructuredLogWithCorrelationIdAndContractFields() throws Exception {
    MvcResult result =
        mockMvc
            .perform(get("/health").header(CorrelationIdFilter.HEADER_NAME, "test-corr-id-42"))
            .andReturn();

    assertThat(result.getResponse().getHeader(CorrelationIdFilter.HEADER_NAME))
        .isEqualTo("test-corr-id-42");
    assertThat(appender.list).hasSize(1);
    ILoggingEvent event = appender.list.get(0);
    assertThat(event.getMDCPropertyMap())
        .containsEntry(LogFields.CORRELATION_ID, "test-corr-id-42")
        .containsEntry(LogFields.OPERATION, "http")
        .containsEntry(LogFields.EVENT_TYPE, "request.completed")
        .containsEntry(LogFields.HTTP_METHOD, "GET")
        .containsEntry(LogFields.HTTP_PATH, "/health")
        .containsEntry(LogFields.HTTP_STATUS, "200");
  }
}
