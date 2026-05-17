package com.aisre.catalog.mapping;

import com.aisre.catalog.common.errors.FieldError;
import com.aisre.catalog.supplier.SupplierNotFoundException;
import com.aisre.catalog.supplier.SupplierRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Business logic for the mapping feature. */
@Service
public class MappingService {

  private final MappingRepository mappingRepository;
  private final MappingVersionRepository versionRepository;
  private final SupplierRepository supplierRepository;
  private final MappingSpecValidator specValidator;
  private final MappingEngine engine;

  public MappingService(
      MappingRepository mappingRepository,
      MappingVersionRepository versionRepository,
      SupplierRepository supplierRepository,
      MappingSpecValidator specValidator,
      MappingEngine engine) {
    this.mappingRepository = mappingRepository;
    this.versionRepository = versionRepository;
    this.supplierRepository = supplierRepository;
    this.specValidator = specValidator;
    this.engine = engine;
  }

  @Transactional
  public MappingResponse create(MappingRequest request) {
    validateSpec(request.spec());

    if (!supplierRepository.existsById(request.supplierId())) {
      throw new SupplierNotFoundException(request.supplierId());
    }

    Mapping mapping = new Mapping();
    mapping.setSupplierId(request.supplierId());
    mapping.setName(request.name());
    mapping.setActive(true);
    mapping = mappingRepository.save(mapping);

    MappingVersion version = new MappingVersion();
    version.setMappingId(mapping.getId());
    version.setVersion(1);
    version.setSpec(request.spec());
    version.setActive(true);
    version = versionRepository.save(version);

    return MappingResponse.from(mapping, List.of(version));
  }

  @Transactional
  public MappingResponse addVersion(Long mappingId, MappingVersionRequest request) {
    validateSpec(request.spec());

    Mapping mapping =
        mappingRepository
            .findById(mappingId)
            .orElseThrow(() -> new MappingNotFoundException(mappingId));

    int nextVersion = versionRepository.findMaxVersion(mappingId) + 1;

    if (request.makeActive()) {
      versionRepository.deactivateAllVersions(mappingId);
    }

    MappingVersion version = new MappingVersion();
    version.setMappingId(mappingId);
    version.setVersion(nextVersion);
    version.setSpec(request.spec());
    version.setActive(request.makeActive());
    versionRepository.save(version);

    return toResponse(mapping);
  }

  @Transactional(readOnly = true)
  public List<MappingResponse> list(Long supplierId) {
    List<Mapping> mappings =
        supplierId != null
            ? mappingRepository.findBySupplierId(supplierId)
            : mappingRepository.findAll();
    return mappings.stream().map(this::toResponse).toList();
  }

  @Transactional(readOnly = true)
  public MappingResponse getById(Long id) {
    Mapping mapping =
        mappingRepository.findById(id).orElseThrow(() -> new MappingNotFoundException(id));
    return toResponse(mapping);
  }

  @Transactional(readOnly = true)
  public MappingResult preview(Long mappingId, PreviewRequest request) {
    MappingVersion version =
        versionRepository
            .findByMappingIdAndActiveTrue(mappingId)
            .orElseThrow(() -> new MappingNotFoundException(mappingId));
    return engine.apply(version.getSpec(), request.row());
  }

  private void validateSpec(MappingSpec spec) {
    List<FieldError> errors = specValidator.validate(spec);
    if (!errors.isEmpty()) {
      throw new InvalidMappingSpecException(errors);
    }
  }

  private MappingResponse toResponse(Mapping mapping) {
    List<MappingVersion> versions =
        versionRepository.findByMappingIdOrderByVersionAsc(mapping.getId());
    return MappingResponse.from(mapping, versions);
  }
}
