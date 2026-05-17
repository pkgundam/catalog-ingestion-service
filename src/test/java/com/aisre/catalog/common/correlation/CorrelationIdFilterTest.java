package com.aisre.catalog.common.correlation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CorrelationIdFilterTest {

  private final CorrelationIdFilter filter = new CorrelationIdFilter();

  @AfterEach
  void clearMdc() {
    MDC.clear();
  }

  @Test
  void generatesCorrelationIdWhenHeaderAbsent() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    MockHttpServletResponse response = new MockHttpServletResponse();
    String[] capturedFromMdc = new String[1];

    FilterChain chain =
        (req, res) -> capturedFromMdc[0] = MDC.get(CorrelationIdFilter.CORRELATION_ID_KEY);

    filter.doFilter(request, response, chain);

    assertThat(capturedFromMdc[0]).isNotBlank();
    assertThat(response.getHeader(CorrelationIdFilter.HEADER_NAME)).isEqualTo(capturedFromMdc[0]);
  }

  @Test
  void echoesCorrelationIdFromHeader() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(CorrelationIdFilter.HEADER_NAME, "client-supplied-id-123");
    MockHttpServletResponse response = new MockHttpServletResponse();
    String[] capturedFromMdc = new String[1];

    FilterChain chain =
        (req, res) -> capturedFromMdc[0] = MDC.get(CorrelationIdFilter.CORRELATION_ID_KEY);

    filter.doFilter(request, response, chain);

    assertThat(capturedFromMdc[0]).isEqualTo("client-supplied-id-123");
    assertThat(response.getHeader(CorrelationIdFilter.HEADER_NAME))
        .isEqualTo("client-supplied-id-123");
  }

  @Test
  void clearsMdcAfterRequest() throws Exception {
    HttpServletRequest request = new MockHttpServletRequest();
    HttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, (req, res) -> {});

    assertThat(MDC.get(CorrelationIdFilter.CORRELATION_ID_KEY)).isNull();
  }

  @Test
  void clearsMdcEvenWhenChainThrows() {
    HttpServletRequest request = new MockHttpServletRequest();
    HttpServletResponse response = new MockHttpServletResponse();
    FilterChain failing =
        (req, res) -> {
          throw new RuntimeException("downstream boom");
        };

    assertThatCode(() -> filter.doFilter(request, response, failing))
        .isInstanceOf(RuntimeException.class);
    assertThat(MDC.get(CorrelationIdFilter.CORRELATION_ID_KEY)).isNull();
  }
}
