package com.aisre.catalog.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

class StructuredLoggerTest {

  private Logger underlying;
  private ListAppender<ILoggingEvent> appender;
  private StructuredLogger logger;

  @BeforeEach
  void setUp() {
    underlying = (Logger) LoggerFactory.getLogger(StructuredLoggerTest.class);
    appender = new ListAppender<>();
    appender.start();
    underlying.addAppender(appender);
    logger = StructuredLogger.forClass(StructuredLoggerTest.class);
  }

  @AfterEach
  void tearDown() {
    underlying.detachAppender(appender);
    MDC.clear();
  }

  @Test
  void infoEmitsEventTypeAndFieldsAtInfoLevel() {
    logger.info(
        "ingestion.completed",
        Map.of(LogFields.OPERATION, "product-ingestion", LogFields.INGESTION_ID, "ing-001"));

    assertThat(appender.list).hasSize(1);
    ILoggingEvent event = appender.list.get(0);
    assertThat(event.getLevel()).isEqualTo(Level.INFO);
    assertThat(event.getMDCPropertyMap())
        .containsEntry(LogFields.EVENT_TYPE, "ingestion.completed")
        .containsEntry(LogFields.OPERATION, "product-ingestion")
        .containsEntry(LogFields.INGESTION_ID, "ing-001");
  }

  @Test
  void errorEmitsAtErrorLevelWithThrowableAndExceptionType() {
    Throwable cause = new IllegalStateException("boom");

    logger.error(
        "ingestion.row_failed",
        cause,
        Map.of(
            LogFields.ERROR_CODE, "PRICE_PARSE_FAILED", LogFields.OPERATION, "product-ingestion"));

    assertThat(appender.list).hasSize(1);
    ILoggingEvent event = appender.list.get(0);
    assertThat(event.getLevel()).isEqualTo(Level.ERROR);
    assertThat(event.getThrowableProxy().getClassName())
        .isEqualTo(IllegalStateException.class.getName());
    assertThat(event.getMDCPropertyMap())
        .containsEntry(LogFields.EVENT_TYPE, "ingestion.row_failed")
        .containsEntry(LogFields.ERROR_CODE, "PRICE_PARSE_FAILED")
        .containsEntry(LogFields.EXCEPTION_TYPE, IllegalStateException.class.getName());
  }

  @Test
  void mdcIsRestoredAfterEmission() {
    MDC.put(LogFields.CORRELATION_ID, "pre-existing-id");

    logger.info("event.x", Map.of(LogFields.OPERATION, "noop"));

    assertThat(MDC.get(LogFields.CORRELATION_ID)).isEqualTo("pre-existing-id");
    assertThat(MDC.get(LogFields.EVENT_TYPE)).isNull();
    assertThat(MDC.get(LogFields.OPERATION)).isNull();
  }
}
