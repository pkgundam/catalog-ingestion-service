package com.aisre.catalog.publish;

class PublishTimeoutException extends RuntimeException {

  PublishTimeoutException(Long jobId) {
    super("Publish job " + jobId + " timed out during simulation");
  }
}
