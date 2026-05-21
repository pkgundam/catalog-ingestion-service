package com.aisre.catalog.demo;

import com.aisre.catalog.common.errors.ApiException;
import com.aisre.catalog.common.errors.ErrorCode;
import java.util.List;
import org.springframework.http.HttpStatus;

/** Thrown when a caller asks {@code POST /demo/scenarios/{id}/trigger} for an unknown scenario. */
public class DemoScenarioNotFoundException extends ApiException {

  public DemoScenarioNotFoundException(String scenarioId) {
    super(
        ErrorCode.DEMO_SCENARIO_NOT_FOUND,
        HttpStatus.NOT_FOUND,
        "Unknown demo scenario: " + scenarioId,
        List.of());
  }
}
