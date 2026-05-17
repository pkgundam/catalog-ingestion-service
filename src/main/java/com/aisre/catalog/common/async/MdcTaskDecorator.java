package com.aisre.catalog.common.async;

import java.util.Map;
import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;

/**
 * Copies the submitting thread's MDC into the worker thread so async work emits log lines with the
 * same {@code correlationId} (and other contract fields) as the request that originated it.
 * Restores the previous worker-thread MDC after the runnable completes so a pooled thread does not
 * leak context into its next task.
 */
public class MdcTaskDecorator implements TaskDecorator {

  @Override
  public Runnable decorate(Runnable runnable) {
    Map<String, String> submittingContext = MDC.getCopyOfContextMap();
    return () -> {
      Map<String, String> previous = MDC.getCopyOfContextMap();
      try {
        if (submittingContext != null) {
          MDC.setContextMap(submittingContext);
        } else {
          MDC.clear();
        }
        runnable.run();
      } finally {
        if (previous != null) {
          MDC.setContextMap(previous);
        } else {
          MDC.clear();
        }
      }
    };
  }
}
