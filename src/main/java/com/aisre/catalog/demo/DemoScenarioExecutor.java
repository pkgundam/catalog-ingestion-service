package com.aisre.catalog.demo;

import com.aisre.catalog.common.logging.LogFields;
import com.aisre.catalog.common.logging.StructuredLogger;
import com.aisre.catalog.ingestion.IngestionResponse;
import com.aisre.catalog.ingestion.IngestionService;
import com.aisre.catalog.ingestion.IngestionWorker;
import com.aisre.catalog.mapping.MappingRequest;
import com.aisre.catalog.mapping.MappingResponse;
import com.aisre.catalog.mapping.MappingService;
import com.aisre.catalog.mapping.MappingSpec;
import com.aisre.catalog.mapping.MappingSpec.MappingRule;
import com.aisre.catalog.product.Product;
import com.aisre.catalog.product.ProductRepository;
import com.aisre.catalog.product.ProductSearchRequest;
import com.aisre.catalog.product.ProductSearchResponse;
import com.aisre.catalog.product.ProductService;
import com.aisre.catalog.publish.CatalogPublishResponse;
import com.aisre.catalog.publish.CatalogPublishService;
import com.aisre.catalog.publish.PublishWorker;
import com.aisre.catalog.supplier.Supplier;
import com.aisre.catalog.supplier.SupplierRequest;
import com.aisre.catalog.supplier.SupplierService;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Orchestrates one demo scenario invocation into the underlying production services. Each {@code
 * triggerXxx} method drives the same code paths the existing controllers do — no business logic is
 * duplicated; the demo executor is a thin orchestrator that picks the right inputs.
 *
 * <p>Synchronous setup happens on the request thread (supplier + mapping + job row + product
 * inserts); the heavyweight work (CSV processing, publish loop) is delegated to {@link
 * IngestionWorker#run(Long)} / {@link PublishWorker#run(Long)} which are {@code @Async}. {@code
 * MdcTaskDecorator} propagates the request's correlationId into the async worker thread so every
 * log line emitted by the worker carries the same key the {@link DemoTriggerResponse} returns —
 * AI-SRE Logger Agent runs one correlation-id-mode KQL and sees the whole story.
 *
 * <p>Bean is only loaded when {@code app.poc-mode=true}.
 */
@Component
@ConditionalOnProperty(name = "app.poc-mode", havingValue = "true")
public class DemoScenarioExecutor {

  private static final StructuredLogger log = StructuredLogger.forClass(DemoScenarioExecutor.class);

  /** Mappings used by ingestion scenarios — happy-path rule set, used for everything except NPE. */
  private static final MappingSpec STANDARD_SPEC =
      new MappingSpec(
          List.of(
              new MappingRule("sku", "productId", true, null, null),
              new MappingRule("title", "name", true, null, null),
              new MappingRule("price", "price", true, "parsePrice", null),
              new MappingRule("category", "categoryId", true, "lookupCategory", null),
              new MappingRule("image", "media.primaryImage", false, null, null)),
          List.of("APPAREL", "ELECTRONICS"));

  /**
   * Mapping used by the NPE scenario — adds a non-required {@code brand} rule with a {@code trim}
   * transform. When the uploaded CSV omits the {@code brand} column, value=null falls through the
   * buggy guard in MappingEngine.apply and {@code "trim".apply(null)} throws NPE.
   */
  private static final MappingSpec NPE_SPEC =
      new MappingSpec(
          List.of(
              new MappingRule("sku", "productId", true, null, null),
              new MappingRule("title", "name", true, null, null),
              new MappingRule("price", "price", true, "parsePrice", null),
              new MappingRule("category", "categoryId", true, "lookupCategory", null),
              new MappingRule("brand", "brand", false, "trim", null),
              new MappingRule("image", "media.primaryImage", false, null, null)),
          List.of("APPAREL", "ELECTRONICS"));

  private final DemoScenarioRegistry registry;
  private final SupplierService supplierService;
  private final MappingService mappingService;
  private final IngestionService ingestionService;
  private final IngestionWorker ingestionWorker;
  private final CatalogPublishService publishService;
  private final PublishWorker publishWorker;
  private final ProductRepository productRepository;
  private final ProductService productService;

  public DemoScenarioExecutor(
      DemoScenarioRegistry registry,
      SupplierService supplierService,
      MappingService mappingService,
      IngestionService ingestionService,
      IngestionWorker ingestionWorker,
      CatalogPublishService publishService,
      PublishWorker publishWorker,
      ProductRepository productRepository,
      ProductService productService) {
    this.registry = registry;
    this.supplierService = supplierService;
    this.mappingService = mappingService;
    this.ingestionService = ingestionService;
    this.ingestionWorker = ingestionWorker;
    this.publishService = publishService;
    this.publishWorker = publishWorker;
    this.productRepository = productRepository;
    this.productService = productService;
  }

  /**
   * Dispatch a trigger request. Throws {@link DemoScenarioNotFoundException} for unknown ids;
   * otherwise returns a {@link DemoTriggerResponse} with the seed IDs and (for the silent-bug
   * scenario) the inline evidence the agent / UI needs.
   */
  public DemoTriggerResponse trigger(String scenarioId, String correlationId) throws IOException {
    DemoScenario scenario =
        registry
            .findById(scenarioId)
            .orElseThrow(() -> new DemoScenarioNotFoundException(scenarioId));

    DemoTriggerResponse response =
        switch (scenarioId) {
          case "missing-required-field" ->
              triggerIngestionCsv(scenario, correlationId, "seed_missing_required_field.csv", null);
          case "null-image" ->
              triggerIngestionCsv(scenario, correlationId, "seed_null_image.csv", null);
          case "price-parse-failed" ->
              triggerIngestionCsv(scenario, correlationId, "seed_bad_price.csv", null);
          case "unknown-category" ->
              triggerIngestionCsv(scenario, correlationId, "seed_unknown_category.csv", null);
          case "duplicate-sku" ->
              triggerIngestionCsv(scenario, correlationId, "seed_duplicate_sku.csv", null);
          case "bogus-mapping-version" ->
              triggerIngestionCsv(
                  scenario, correlationId, "seed_happy_path.csv", "bogusMappingVersion");
          case "unsupported-format" ->
              triggerIngestionCsv(
                  scenario, correlationId, "seed_happy_path.csv", "unsupportedFormat");
          case "publish-timeout" -> triggerPublishTimeout(scenario, correlationId);
          case "plant-bug-npe" -> triggerPlantBugNpe(scenario, correlationId);
          case "plant-bug-category-drop" -> triggerPlantBugCategoryDrop(scenario, correlationId);
          default -> throw new DemoScenarioNotFoundException(scenarioId);
        };

    Map<String, String> fields = new HashMap<>();
    fields.put(LogFields.CORRELATION_ID, correlationId);
    fields.put(LogFields.OPERATION, "demo.trigger");
    fields.put("scenarioId", scenarioId);
    if (response.workflowSeedIds() != null) {
      WorkflowSeedIds ids = response.workflowSeedIds();
      if (ids.supplierId() != null)
        fields.put(LogFields.SUPPLIER_ID, String.valueOf(ids.supplierId()));
      if (ids.mappingId() != null)
        fields.put(LogFields.MAPPING_ID, String.valueOf(ids.mappingId()));
      if (ids.ingestionJobId() != null)
        fields.put(LogFields.INGESTION_ID, String.valueOf(ids.ingestionJobId()));
      if (ids.publishJobId() != null)
        fields.put(LogFields.PUBLISH_JOB_ID, String.valueOf(ids.publishJobId()));
    }
    log.info("demo.scenario.triggered", fields);

    return response;
  }

  // ──────────────────────────────────────────────────────────────────────────
  // Per-scenario implementations
  // ──────────────────────────────────────────────────────────────────────────

  private DemoTriggerResponse triggerIngestionCsv(
      DemoScenario scenario, String correlationId, String csvResource, String simulate)
      throws IOException {
    Supplier supplier = createDemoSupplier(scenario.id());
    MappingResponse mapping = createMapping(supplier.getId(), scenario.id(), STANDARD_SPEC);
    IngestionResponse job =
        runIngestion(supplier.getId(), mapping.id(), correlationId, csvResource, simulate);
    return baseResponse(scenario, correlationId)
        .seeds(new WorkflowSeedIds(supplier.getId(), mapping.id(), job.id(), null))
        .build();
  }

  private DemoTriggerResponse triggerPublishTimeout(DemoScenario scenario, String correlationId) {
    CatalogPublishResponse publishJob = publishService.create("timeout", correlationId);
    publishWorker.run(publishJob.id());
    return baseResponse(scenario, correlationId)
        .seeds(new WorkflowSeedIds(null, null, null, publishJob.id()))
        .build();
  }

  private DemoTriggerResponse triggerPlantBugNpe(DemoScenario scenario, String correlationId)
      throws IOException {
    Supplier supplier = createDemoSupplier(scenario.id());
    MappingResponse mapping = createMapping(supplier.getId(), scenario.id(), NPE_SPEC);
    IngestionResponse job =
        runIngestion(
            supplier.getId(), mapping.id(), correlationId, "seed_npe_missing_column.csv", null);
    return baseResponse(scenario, correlationId)
        .seeds(new WorkflowSeedIds(supplier.getId(), mapping.id(), job.id(), null))
        .build();
  }

  /**
   * Plant-bug A: the categoryId filter on ProductRepository.search is silently dropped, so the
   * response contains products from every category. We insert two products (one APPAREL, one
   * ELECTRONICS) directly via the repository, fire the search synchronously, and embed both the
   * request and response in {@code inlineEvidence} so the AI-SRE agent (or the Next.js console) can
   * see the inconsistency without waiting for any log line — there isn't one to wait for.
   */
  private DemoTriggerResponse triggerPlantBugCategoryDrop(
      DemoScenario scenario, String correlationId) {
    Supplier supplier = createDemoSupplier(scenario.id());
    seedProductForCategory(supplier.getId(), scenario.id(), "APPAREL", 0);
    seedProductForCategory(supplier.getId(), scenario.id(), "ELECTRONICS", 1);

    ProductSearchRequest request =
        new ProductSearchRequest(null, supplier.getId(), "APPAREL", 0, 20);
    ProductSearchResponse search = productService.search(request);

    List<String> categoriesReturned =
        search.content().stream().map(p -> p.categoryId()).distinct().sorted().toList();

    Map<String, Object> evidence = new LinkedHashMap<>();
    Map<String, Object> requestEcho = new LinkedHashMap<>();
    requestEcho.put("supplierId", supplier.getId());
    requestEcho.put("categoryId", "APPAREL");
    requestEcho.put("page", 0);
    requestEcho.put("pageSize", 20);
    evidence.put("request", requestEcho);

    Map<String, Object> responseEcho = new LinkedHashMap<>();
    responseEcho.put("totalCount", search.totalCount());
    responseEcho.put("categoriesReturned", categoriesReturned);
    responseEcho.put("expectedSingleCategory", "APPAREL");
    responseEcho.put(
        "bugDetectedHint",
        categoriesReturned.size() > 1
            ? "search returned multiple categories despite a single-category filter — categoryId clause is being dropped"
            : "filter appears to be applied; if you expected the bug, check ProductRepository.search");
    evidence.put("response", responseEcho);

    return baseResponse(scenario, correlationId)
        .seeds(new WorkflowSeedIds(supplier.getId(), null, null, null))
        .inlineEvidence(evidence)
        .build();
  }

  // ──────────────────────────────────────────────────────────────────────────
  // Shared helpers
  // ──────────────────────────────────────────────────────────────────────────

  private Supplier createDemoSupplier(String scenarioId) {
    String code = "demo-" + scenarioId + "-" + Instant.now().toEpochMilli();
    return supplierService.create(new SupplierRequest(code, "Demo (" + scenarioId + ")"));
  }

  private MappingResponse createMapping(Long supplierId, String scenarioId, MappingSpec spec) {
    return mappingService.create(
        new MappingRequest(supplierId, "Demo mapping (" + scenarioId + ")", spec));
  }

  private IngestionResponse runIngestion(
      Long supplierId, Long mappingId, String correlationId, String csvResource, String simulate)
      throws IOException {
    MultipartFile file = readDemoCsv(csvResource);
    IngestionResponse response =
        ingestionService.create(file, supplierId, mappingId, correlationId, simulate);
    ingestionWorker.run(response.id());
    return response;
  }

  private MultipartFile readDemoCsv(String resourceName) throws IOException {
    ClassPathResource resource = new ClassPathResource("demo-samples/" + resourceName);
    try (InputStream in = resource.getInputStream()) {
      byte[] bytes = in.readAllBytes();
      return new InMemoryMultipartFile("file", resourceName, "text/csv", bytes);
    }
  }

  private void seedProductForCategory(
      Long supplierId, String scenarioId, String categoryId, int index) {
    Product product = new Product();
    product.setProductId(
        "DEMO-"
            + scenarioId.toUpperCase(Locale.ROOT).replace("-", "_")
            + "-"
            + categoryId
            + "-"
            + index);
    product.setSupplierId(supplierId);
    product.setName("Demo product " + categoryId + " #" + index);
    product.setPrice(new BigDecimal("19.99"));
    product.setCurrency("USD");
    product.setCategoryId(categoryId);
    product.setStatus("ACTIVE");
    product.setAttributes(Map.of());
    productRepository.save(product);
  }

  private DemoTriggerResponseBuilder baseResponse(DemoScenario scenario, String correlationId) {
    return new DemoTriggerResponseBuilder(scenario, correlationId);
  }

  /** Compact builder so each per-scenario method reads top-to-bottom rather than ceremony-first. */
  private static final class DemoTriggerResponseBuilder {

    private final DemoScenario scenario;
    private final String correlationId;
    private WorkflowSeedIds seeds;
    private Map<String, Object> inlineEvidence;

    DemoTriggerResponseBuilder(DemoScenario scenario, String correlationId) {
      this.scenario = scenario;
      this.correlationId = correlationId;
    }

    DemoTriggerResponseBuilder seeds(WorkflowSeedIds seeds) {
      this.seeds = seeds;
      return this;
    }

    DemoTriggerResponseBuilder inlineEvidence(Map<String, Object> inlineEvidence) {
      this.inlineEvidence = inlineEvidence;
      return this;
    }

    DemoTriggerResponse build() {
      return new DemoTriggerResponse(
          scenario.id(),
          correlationId,
          seeds,
          scenario.expectedLogEvents(),
          scenario.expectedClassification(),
          scenario.silentBug(),
          Instant.now(),
          inlineEvidence);
    }
  }
}
