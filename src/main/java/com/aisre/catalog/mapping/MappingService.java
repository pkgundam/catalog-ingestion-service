package com.aisre.catalog.mapping;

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

  public MappingService(
      MappingRepository mappingRepository,
      MappingVersionRepository versionRepository,
      SupplierRepository supplierRepository) {
    this.mappingRepository = mappingRepository;
    this.versionRepository = versionRepository;
    this.supplierRepository = supplierRepository;
  }

  @Transactional
  public MappingResponse create(MappingRequest request) {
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

  private MappingResponse toResponse(Mapping mapping) {
    List<MappingVersion> versions =
        versionRepository.findByMappingIdOrderByVersionAsc(mapping.getId());
    return MappingResponse.from(mapping, versions);
  }
}
