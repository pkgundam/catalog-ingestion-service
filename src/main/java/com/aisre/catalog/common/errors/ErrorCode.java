package com.aisre.catalog.common.errors;

/**
 * Canonical error codes emitted on the {@link ApiErrorResponse} envelope and in the AI-SRE
 * structured log line. The same enum is referenced by {@code ValidationError} rows in later feature
 * tasks so a downstream consumer sees one shared vocabulary across API + DB. Add new codes here as
 * features surface them; do not invent ad-hoc strings.
 */
public enum ErrorCode {
  VALIDATION_FAILED,
  INTERNAL_ERROR,
  DUPLICATE_SUPPLIER_CODE,
  SUPPLIER_NOT_FOUND,
  MAPPING_NOT_FOUND,
  INVALID_MAPPING_SPEC,
  PRODUCT_NOT_FOUND
}
