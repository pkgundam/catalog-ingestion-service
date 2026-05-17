package com.aisre.catalog.common.storage;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalFileStorageTest {

  @TempDir Path tempDir;

  private LocalFileStorage storage;

  @BeforeEach
  void setUp() {
    storage = new LocalFileStorage(tempDir);
  }

  // ---- store + read round-trip --------------------------------------------------

  @Test
  void storeAndReadRoundTrip_returnsSameBytes() throws IOException {
    byte[] original = "hello, catalog!".getBytes(UTF_8);
    String fileKey = storage.store(new ByteArrayInputStream(original), "test.csv");

    try (InputStream result = storage.read(fileKey)) {
      assertThat(result.readAllBytes()).isEqualTo(original);
    }
  }

  @Test
  void store_returnsFileKeyWithCorrectExtension() throws IOException {
    byte[] bytes = "data".getBytes(UTF_8);
    String fileKey = storage.store(new ByteArrayInputStream(bytes), "products.csv");

    assertThat(fileKey).endsWith(".csv");
  }

  @Test
  void store_returnsFileKeyWithExtensionFromFilenameWithMultipleDots() throws IOException {
    byte[] bytes = "data".getBytes(UTF_8);
    String fileKey = storage.store(new ByteArrayInputStream(bytes), "my.supplier.products.csv");

    assertThat(fileKey).endsWith(".csv");
  }

  @Test
  void store_returnsFileKeyWithNoExtensionWhenOriginalNameHasNone() throws IOException {
    byte[] bytes = "raw".getBytes(UTF_8);
    String fileKey = storage.store(new ByteArrayInputStream(bytes), "rawdata");

    // UUID has 36 chars; no dot after it
    assertThat(fileKey).hasSize(36);
  }

  @Test
  void store_returnsUniqueKeysForMultipleCalls() throws IOException {
    byte[] bytes = "x".getBytes(UTF_8);
    String key1 = storage.store(new ByteArrayInputStream(bytes), "a.csv");
    String key2 = storage.store(new ByteArrayInputStream(bytes), "b.csv");

    assertThat(key1).isNotEqualTo(key2);
  }

  // ---- auto-create directory ---------------------------------------------------

  @Test
  void store_autoCreatesStorageDirectoryOnFirstCall() throws IOException {
    Path subDir = tempDir.resolve("nested/uploads");
    LocalFileStorage storageWithSubDir = new LocalFileStorage(subDir);

    assertThat(subDir).doesNotExist();

    storageWithSubDir.store(new ByteArrayInputStream("x".getBytes(UTF_8)), "f.txt");

    assertThat(subDir).isDirectory();
  }

  // ---- read missing key --------------------------------------------------------

  @Test
  void read_throwsFileNotFoundInStorageExceptionForUnknownKey() {
    assertThatThrownBy(() -> storage.read("does-not-exist.csv"))
        .isInstanceOf(FileNotFoundInStorageException.class)
        .hasMessageContaining("does-not-exist.csv");
  }

  @Test
  void read_fileNotFoundExceptionExposesFileKey() {
    assertThatThrownBy(() -> storage.read("missing.csv"))
        .isInstanceOf(FileNotFoundInStorageException.class)
        .satisfies(
            ex ->
                assertThat(((FileNotFoundInStorageException) ex).getFileKey())
                    .isEqualTo("missing.csv"));
  }

  // ---- delete ------------------------------------------------------------------

  @Test
  void delete_removesStoredFile() throws IOException {
    String fileKey = storage.store(new ByteArrayInputStream("bye".getBytes(UTF_8)), "bye.txt");

    storage.delete(fileKey);

    assertThat(Files.exists(tempDir.resolve(fileKey))).isFalse();
  }

  @Test
  void delete_isIdempotentForUnknownKey() throws IOException {
    // Should not throw for a non-existent key
    storage.delete("ghost.csv");
  }
}
