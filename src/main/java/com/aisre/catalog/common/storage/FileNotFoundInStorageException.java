package com.aisre.catalog.common.storage;

/**
 * Thrown by {@link FileStorage#read} when the supplied {@code fileKey} does not correspond to any
 * stored file. Distinct from {@link StorageException} so callers can map this to HTTP 404 while
 * treating other storage faults as 500.
 */
public class FileNotFoundInStorageException extends RuntimeException {

  private final String fileKey;

  public FileNotFoundInStorageException(String fileKey) {
    super("No stored file found for key: " + fileKey);
    this.fileKey = fileKey;
  }

  public String getFileKey() {
    return fileKey;
  }
}
