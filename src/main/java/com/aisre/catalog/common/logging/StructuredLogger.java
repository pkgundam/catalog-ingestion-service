package com.aisre.catalog.common.logging;

import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

/**
 * Thin wrapper around SLF4J that pushes the AI-SRE contract fields into MDC for the duration of a
 * single log emission, then restores the previous values. Forces callers to use {@link LogFields}
 * constants so field names cannot drift.
 *
 * <p>The {@code LogstashEncoder} configured in {@code logback-spring.xml} serialises MDC entries
 * directly into the JSON line, so a {@code logger.info(eventType, fields)} call ends up emitting
 * one structured JSON document containing every field in the map plus the static {@code service} /
 * {@code environment} / {@code version} custom fields from the encoder config.
 */
public final class StructuredLogger {

  private final Logger delegate;

  private StructuredLogger(Logger delegate) {
    this.delegate = delegate;
  }

  public static StructuredLogger forClass(Class<?> type) {
    return new StructuredLogger(LoggerFactory.getLogger(type));
  }

  public void info(String eventType, Map<String, String> fields) {
    withMdc(eventType, null, fields, () -> delegate.info(eventType));
  }

  public void error(String eventType, Throwable cause, Map<String, String> fields) {
    withMdc(eventType, cause, fields, () -> delegate.error(eventType, cause));
  }

  private void withMdc(
      String eventType, Throwable cause, Map<String, String> fields, Runnable emit) {
    Map<String, String> previous = new HashMap<>();
    previous.put(LogFields.EVENT_TYPE, MDC.get(LogFields.EVENT_TYPE));
    for (String key : fields.keySet()) {
      previous.put(key, MDC.get(key));
    }
    if (cause != null) {
      previous.put(LogFields.EXCEPTION_TYPE, MDC.get(LogFields.EXCEPTION_TYPE));
    }

    try {
      MDC.put(LogFields.EVENT_TYPE, eventType);
      fields.forEach(MDC::put);
      if (cause != null) {
        MDC.put(LogFields.EXCEPTION_TYPE, cause.getClass().getName());
      }
      emit.run();
    } finally {
      previous.forEach(
          (key, value) -> {
            if (value == null) {
              MDC.remove(key);
            } else {
              MDC.put(key, value);
            }
          });
    }
  }
}
