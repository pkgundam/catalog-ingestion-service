package com.aisre.catalog.common.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Externalized configuration for the storage subsystem. Bound from the {@code storage.*} namespace
 * in {@code application.yml} / environment variables.
 */
@ConfigurationProperties(prefix = "storage")
public class StorageProperties {

  private Local local = new Local();

  public Local getLocal() {
    return local;
  }

  public void setLocal(Local local) {
    this.local = local;
  }

  /** Settings for {@link LocalFileStorage}. */
  public static class Local {

    /** Root directory under which uploaded files are stored. Created automatically on first use. */
    private String dir = "./data/uploads";

    public String getDir() {
      return dir;
    }

    public void setDir(String dir) {
      this.dir = dir;
    }
  }
}
