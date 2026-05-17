package com.aisre.catalog.common.correlation;

import com.aisre.catalog.common.logging.LogFields;
import com.aisre.catalog.common.logging.StructuredLogger;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Pulls (or generates) the per-request correlation id, places it in MDC for the duration of the
 * request, echoes it back on the response, and emits one structured log line per request. Runs
 * before any other filter so downstream code (controllers, advice, async work) can rely on {@code
 * MDC.get(LogFields.CORRELATION_ID)} being populated.
 */
@Component
public class CorrelationIdFilter extends OncePerRequestFilter {

  public static final String HEADER_NAME = "X-Correlation-Id";
  public static final String CORRELATION_ID_KEY = LogFields.CORRELATION_ID;

  private static final StructuredLogger LOG = StructuredLogger.forClass(CorrelationIdFilter.class);

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {

    String correlationId = request.getHeader(HEADER_NAME);
    if (correlationId == null || correlationId.isBlank()) {
      correlationId = UUID.randomUUID().toString();
    }

    MDC.put(CORRELATION_ID_KEY, correlationId);
    response.setHeader(HEADER_NAME, correlationId);

    try {
      chain.doFilter(request, response);
      LOG.info(
          "request.completed",
          Map.of(
              LogFields.OPERATION,
              "http",
              LogFields.HTTP_METHOD,
              request.getMethod(),
              LogFields.HTTP_PATH,
              request.getRequestURI(),
              LogFields.HTTP_STATUS,
              String.valueOf(response.getStatus())));
    } finally {
      MDC.remove(CORRELATION_ID_KEY);
    }
  }
}
