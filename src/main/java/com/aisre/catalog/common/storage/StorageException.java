package com.aisre.catalog.common.storage;

/**
 * Wraps infrastructure faults from the underlying storage backend (I/O errors, permission problems,
 * network failures for remote implementations). Distinct from {@link
 * FileNotFoundInStorageException} which represents a logical "key not found" condition.
 */
public class StorageException extends RuntimeException {

  public StorageException(String message, Throwable cause) {
    super(message, cause);
  }
}
