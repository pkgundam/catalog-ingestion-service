package com.aisre.catalog.common.logging;

/**
 * Canonical MDC / log-field names for the AI-SRE structured-logging contract (PRD-03). Centralised
 * so misspellings cannot drift into individual call sites. Add new constants here as features
 * surface them; do not invent field names ad-hoc at the call site.
 */
public final class LogFields {

  // Identity / context (set by logback-spring.xml customFields or the correlation filter)
  public static final String SERVICE = "service";
  public static final String ENVIRONMENT = "environment";
  public static final String VERSION = "version";
  public static final String CORRELATION_ID = "correlationId";
  public static final String TRACE_ID = "traceId";

  // Event classification
  public static final String OPERATION = "operation";
  public static final String EVENT_TYPE = "eventType";
  public static final String SEVERITY = "severity";

  // Error context
  public static final String ERROR_CODE = "errorCode";
  public static final String EXCEPTION_TYPE = "exceptionType";
  public static final String FIELD_PATH = "fieldPath";

  // HTTP request context (populated by CorrelationIdFilter)
  public static final String HTTP_METHOD = "httpMethod";
  public static final String HTTP_PATH = "httpPath";
  public static final String HTTP_STATUS = "httpStatus";

  // Domain identifiers (populated by feature code as work flows through)
  public static final String SUPPLIER_ID = "supplierId";
  public static final String MAPPING_ID = "mappingId";
  public static final String MAPPING_VERSION = "mappingVersion";
  public static final String INGESTION_ID = "ingestionId";
  public static final String FILE_NAME = "fileName";
  public static final String PUBLISH_JOB_ID = "publishJobId";

  private LogFields() {}
}
