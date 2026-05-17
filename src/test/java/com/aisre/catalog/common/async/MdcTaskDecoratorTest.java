package com.aisre.catalog.common.async;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class MdcTaskDecoratorTest {

  private final MdcTaskDecorator decorator = new MdcTaskDecorator();

  @AfterEach
  void clearMdc() {
    MDC.clear();
  }

  @Test
  void copiesMdcFromSubmittingThreadIntoWorkerThread() throws Exception {
    MDC.put("correlationId", "abc-123");
    MDC.put("custom", "value");
    AtomicReference<String> seenCorrelationId = new AtomicReference<>();
    AtomicReference<String> seenCustom = new AtomicReference<>();

    Runnable decorated =
        decorator.decorate(
            () -> {
              seenCorrelationId.set(MDC.get("correlationId"));
              seenCustom.set(MDC.get("custom"));
            });

    Thread worker = new Thread(decorated);
    worker.start();
    worker.join();

    assertThat(seenCorrelationId.get()).isEqualTo("abc-123");
    assertThat(seenCustom.get()).isEqualTo("value");
  }

  @Test
  void workerThreadMdcIsClearedAfterRunCompletes() throws Exception {
    MDC.put("correlationId", "abc-123");
    AtomicReference<String> seenAfter = new AtomicReference<>("not-yet");

    Runnable decorated = decorator.decorate(() -> {});

    Thread worker =
        new Thread(
            () -> {
              decorated.run();
              seenAfter.set(MDC.get("correlationId"));
            });
    worker.start();
    worker.join();

    assertThat(seenAfter.get()).isNull();
  }

  @Test
  void emptySubmittingMdcClearsWorkerMdcDuringRunAndRestoresAfter() throws Exception {
    MDC.clear();
    AtomicReference<String> seenDuring = new AtomicReference<>("not-yet");
    AtomicReference<String> seenAfter = new AtomicReference<>("not-yet");

    Runnable decorated = decorator.decorate(() -> seenDuring.set(MDC.get("workerLeftover")));

    Thread worker =
        new Thread(
            () -> {
              MDC.put("workerLeftover", "from-previous-task");
              decorated.run();
              seenAfter.set(MDC.get("workerLeftover"));
            });
    worker.start();
    worker.join();

    assertThat(seenDuring.get()).isNull();
    assertThat(seenAfter.get()).isEqualTo("from-previous-task");
  }
}
