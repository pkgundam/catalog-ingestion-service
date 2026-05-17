package com.aisre.catalog.common.storage;

import java.io.IOException;
import java.io.InputStream;

/**
 * Seam for file persistence. The local-filesystem implementation ({@link LocalFileStorage}) ships
 * with this milestone; the Azure Blob implementation is deferred to a later milestone. Callers
 * depend only on this interface so swapping implementations requires no controller changes.
 *
 * <p>Errors surface as unchecked exceptions: {@link FileNotFoundInStorageException} for a missing
 * key; {@link StorageException} for infrastructure faults (I/O errors, permission problems, etc.).
 */
public interface FileStorage {

  /**
   * Persist {@code content} and return an opaque file key that can later be passed to {@link #read}
   * or {@link #delete}. The implementation chooses the key format (e.g., UUID + extension).
   *
   * @param content the bytes to store; must be open when passed in — the implementation reads and
   *     closes the stream
   * @param originalName the original filename, used to infer the extension; must not be blank
   * @return an opaque, non-blank file key
   * @throws StorageException if the underlying storage operation fails
   */
  String store(InputStream content, String originalName) throws IOException;

  /**
   * Open and return the stored file identified by {@code fileKey}.
   *
   * @param fileKey the key returned by a prior {@link #store} call
   * @return an open {@link InputStream} positioned at the first byte; caller is responsible for
   *     closing it
   * @throws FileNotFoundInStorageException if {@code fileKey} does not map to a stored file
   * @throws StorageException if the underlying storage operation fails
   */
  InputStream read(String fileKey) throws IOException;

  /**
   * Remove the file identified by {@code fileKey}. Silently succeeds if the key does not exist
   * (idempotent delete).
   *
   * @param fileKey the key returned by a prior {@link #store} call
   * @throws StorageException if the underlying storage operation fails
   */
  void delete(String fileKey) throws IOException;
}
