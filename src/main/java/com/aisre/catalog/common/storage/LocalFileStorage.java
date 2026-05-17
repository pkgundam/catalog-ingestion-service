package com.aisre.catalog.common.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/**
 * Local-filesystem implementation of {@link FileStorage}. Files are stored under the directory
 * configured by {@code storage.local.dir} (default {@code ./data/uploads}). The directory is
 * created automatically on the first {@link #store} call.
 *
 * <p>File keys have the form {@code <UUID><extension>} (e.g., {@code a1b2c3d4-...-ef01.csv}). The
 * extension is derived from the original filename supplied at store time; if no extension is
 * present the file is stored without one.
 *
 * <p>Instantiated and wired by {@link StorageConfig}; not a directly scanned {@code @Component} so
 * that the {@link StorageProperties} binding completes before construction.
 */
public class LocalFileStorage implements FileStorage {

  private final Path rootDir;

  public LocalFileStorage(StorageProperties properties) {
    this.rootDir = Paths.get(properties.getLocal().getDir());
  }

  /**
   * Package-private constructor for testing with an explicit directory, bypassing configuration
   * binding.
   */
  LocalFileStorage(Path rootDir) {
    this.rootDir = rootDir;
  }

  @Override
  public String store(InputStream content, String originalName) throws IOException {
    ensureDirectoryExists();
    String extension = extractExtension(originalName);
    String fileKey = UUID.randomUUID() + extension;
    Path destination = rootDir.resolve(fileKey);
    Files.copy(content, destination, StandardCopyOption.REPLACE_EXISTING);
    return fileKey;
  }

  @Override
  public InputStream read(String fileKey) throws IOException {
    Path target = rootDir.resolve(fileKey);
    if (!Files.exists(target)) {
      throw new FileNotFoundInStorageException(fileKey);
    }
    try {
      return Files.newInputStream(target);
    } catch (IOException e) {
      throw new StorageException("Failed to open stored file for key: " + fileKey, e);
    }
  }

  @Override
  public void delete(String fileKey) throws IOException {
    Path target = rootDir.resolve(fileKey);
    Files.deleteIfExists(target);
  }

  // ---- helpers ----------------------------------------------------------------

  private void ensureDirectoryExists() {
    try {
      Files.createDirectories(rootDir);
    } catch (IOException e) {
      throw new StorageException("Failed to create storage directory: " + rootDir, e);
    }
  }

  private static String extractExtension(String originalName) {
    if (originalName == null || originalName.isBlank()) {
      return "";
    }
    int dot = originalName.lastIndexOf('.');
    return dot >= 0 ? originalName.substring(dot) : "";
  }
}
