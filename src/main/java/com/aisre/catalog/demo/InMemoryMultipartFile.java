package com.aisre.catalog.demo;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.web.multipart.MultipartFile;

/**
 * Minimal in-memory {@link MultipartFile} so the demo executor can drive {@code
 * IngestionService.create(...)} without a servlet multipart parser. Lives in the demo package
 * because it is only relevant when {@code app.poc-mode=true}; production paths use real
 * servlet-uploaded files.
 */
final class InMemoryMultipartFile implements MultipartFile {

  private final String name;
  private final String originalFilename;
  private final String contentType;
  private final byte[] content;

  InMemoryMultipartFile(String name, String originalFilename, String contentType, byte[] content) {
    this.name = name;
    this.originalFilename = originalFilename;
    this.contentType = contentType;
    this.content = content;
  }

  @Override
  public String getName() {
    return name;
  }

  @Override
  public String getOriginalFilename() {
    return originalFilename;
  }

  @Override
  public String getContentType() {
    return contentType;
  }

  @Override
  public boolean isEmpty() {
    return content.length == 0;
  }

  @Override
  public long getSize() {
    return content.length;
  }

  @Override
  public byte[] getBytes() {
    return content;
  }

  @Override
  public InputStream getInputStream() {
    return new ByteArrayInputStream(content);
  }

  @Override
  public void transferTo(File dest) throws IOException {
    Files.write(dest.toPath(), content);
  }

  @Override
  public void transferTo(Path dest) throws IOException {
    Files.write(dest, content);
  }
}
