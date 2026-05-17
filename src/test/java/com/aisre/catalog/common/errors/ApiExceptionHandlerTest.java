package com.aisre.catalog.common.errors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.aisre.catalog.common.correlation.CorrelationIdFilter;
import com.aisre.catalog.common.logging.LogFields;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

class ApiExceptionHandlerTest {

  private Logger handlerLogger;
  private ListAppender<ILoggingEvent> appender;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    handlerLogger = (Logger) LoggerFactory.getLogger(ApiExceptionHandler.class);
    appender = new ListAppender<>();
    appender.start();
    handlerLogger.addAppender(appender);

    mockMvc =
        MockMvcBuilders.standaloneSetup(new TestController())
            .setControllerAdvice(new ApiExceptionHandler())
            .addFilters(new CorrelationIdFilter())
            .build();
  }

  @AfterEach
  void tearDown() {
    handlerLogger.detachAppender(appender);
  }

  @Test
  void apiExceptionReturnsEnvelopeAndEmitsStructuredLog() throws Exception {
    mockMvc
        .perform(get("/test/api-exception").header(CorrelationIdFilter.HEADER_NAME, "corr-ape-1"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.message").value("simulated conflict"))
        .andExpect(jsonPath("$.correlationId").value("corr-ape-1"))
        .andExpect(jsonPath("$.fieldErrors").doesNotExist());

    assertThat(appender.list).hasSize(1);
    ILoggingEvent event = appender.list.get(0);
    assertThat(event.getLevel()).isEqualTo(Level.ERROR);
    assertThat(event.getMDCPropertyMap())
        .containsEntry(LogFields.CORRELATION_ID, "corr-ape-1")
        .containsEntry(LogFields.EVENT_TYPE, "request.failed")
        .containsEntry(LogFields.OPERATION, "http")
        .containsEntry(LogFields.ERROR_CODE, "VALIDATION_FAILED")
        .containsEntry(LogFields.SEVERITY, "P3")
        .containsEntry(LogFields.EXCEPTION_TYPE, TestApiException.class.getName())
        .containsEntry(LogFields.HTTP_METHOD, "GET")
        .containsEntry(LogFields.HTTP_PATH, "/test/api-exception");
  }

  @Test
  void validationFailureReturns400WithPopulatedFieldErrors() throws Exception {
    mockMvc
        .perform(
            post("/test/validated")
                .header(CorrelationIdFilter.HEADER_NAME, "corr-val-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.correlationId").value("corr-val-1"))
        .andExpect(jsonPath("$.fieldErrors").isArray())
        .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));

    assertThat(appender.list).hasSize(1);
    ILoggingEvent event = appender.list.get(0);
    assertThat(event.getLevel()).isEqualTo(Level.ERROR);
    assertThat(event.getMDCPropertyMap())
        .containsEntry(LogFields.ERROR_CODE, "VALIDATION_FAILED")
        .containsEntry(LogFields.SEVERITY, "P3")
        .containsEntry(LogFields.EXCEPTION_TYPE, MethodArgumentNotValidException.class.getName())
        .containsEntry(LogFields.HTTP_METHOD, "POST")
        .containsEntry(LogFields.HTTP_PATH, "/test/validated");
  }

  @Test
  void apiExceptionWithFieldErrorsPropagatesToEnvelope() throws Exception {
    mockMvc
        .perform(
            get("/test/api-exception-with-fields")
                .header(CorrelationIdFilter.HEADER_NAME, "corr-ape-fields"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.correlationId").value("corr-ape-fields"))
        .andExpect(jsonPath("$.fieldErrors").isArray())
        .andExpect(jsonPath("$.fieldErrors[0].field").value("spec.rules[3].transform"))
        .andExpect(jsonPath("$.fieldErrors[0].message").value("Unknown transform 'foo'"))
        .andExpect(jsonPath("$.fieldErrors[1].field").value("supplierId"))
        .andExpect(jsonPath("$.fieldErrors[1].message").value("missing"));
  }

  @Test
  void uncaughtRuntimeExceptionReturns500WithInternalErrorCode() throws Exception {
    mockMvc
        .perform(get("/test/boom").header(CorrelationIdFilter.HEADER_NAME, "corr-boom-1"))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.errorCode").value("INTERNAL_ERROR"))
        .andExpect(jsonPath("$.correlationId").value("corr-boom-1"))
        .andExpect(jsonPath("$.fieldErrors").doesNotExist());

    assertThat(appender.list).hasSize(1);
    ILoggingEvent event = appender.list.get(0);
    assertThat(event.getLevel()).isEqualTo(Level.ERROR);
    assertThat(event.getMDCPropertyMap())
        .containsEntry(LogFields.ERROR_CODE, "INTERNAL_ERROR")
        .containsEntry(LogFields.SEVERITY, "P2")
        .containsEntry(LogFields.EXCEPTION_TYPE, IllegalStateException.class.getName());
  }

  @RestController
  static class TestController {

    @GetMapping("/test/api-exception")
    String throwApi() {
      throw new TestApiException();
    }

    @GetMapping("/test/api-exception-with-fields")
    String throwApiWithFields() {
      throw new TestApiExceptionWithFields();
    }

    @PostMapping("/test/validated")
    String validated(@Valid @RequestBody TestPayload body) {
      return "ok " + body.name();
    }

    @GetMapping("/test/boom")
    String boom() {
      throw new IllegalStateException("kaboom");
    }
  }

  static class TestApiException extends ApiException {
    TestApiException() {
      super(ErrorCode.VALIDATION_FAILED, HttpStatus.CONFLICT, "simulated conflict", List.of());
    }
  }

  static class TestApiExceptionWithFields extends ApiException {
    TestApiExceptionWithFields() {
      super(
          ErrorCode.VALIDATION_FAILED,
          HttpStatus.UNPROCESSABLE_ENTITY,
          "spec validation failed",
          List.of(
              new FieldError("spec.rules[3].transform", "Unknown transform 'foo'"),
              new FieldError("supplierId", "missing")));
    }
  }

  record TestPayload(@NotBlank String name) {}
}
