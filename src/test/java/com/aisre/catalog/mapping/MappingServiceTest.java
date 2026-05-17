package com.aisre.catalog.mapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

import com.aisre.catalog.supplier.SupplierNotFoundException;
import com.aisre.catalog.supplier.SupplierRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MappingServiceTest {

  @Mock private MappingRepository mappingRepository;
  @Mock private MappingVersionRepository versionRepository;
  @Mock private SupplierRepository supplierRepository;
  @Mock private MappingSpecValidator specValidator;
  @Mock private MappingEngine engine;
  @InjectMocks private MappingService service;

  private static final MappingSpec SPEC =
      new MappingSpec(
          List.of(
              new MappingSpec.MappingRule("vendor.sku", "productId", true, null, null),
              new MappingSpec.MappingRule("vendor.cost", "price", true, "parsePrice", null)),
          List.of("APPAREL", "ELECTRONICS"));

  @Test
  void create_supplierNotFound_throws() {
    when(specValidator.validate(any())).thenReturn(List.of());
    when(supplierRepository.existsById(99L)).thenReturn(false);
    assertThatThrownBy(() -> service.create(new MappingRequest(99L, "Test", SPEC)))
        .isInstanceOf(SupplierNotFoundException.class);
  }

  @Test
  void create_validRequest_returnsMappingWithV1Active() {
    when(specValidator.validate(any())).thenReturn(List.of());
    when(supplierRepository.existsById(1L)).thenReturn(true);

    Mapping savedMapping = stubMapping(1L, "My Mapping");
    when(mappingRepository.save(any(Mapping.class))).thenReturn(savedMapping);

    MappingVersion savedVersion = stubVersion(null, 1, SPEC, true);
    when(versionRepository.save(any(MappingVersion.class))).thenReturn(savedVersion);

    MappingResponse response = service.create(new MappingRequest(1L, "My Mapping", SPEC));

    assertThat(response.supplierId()).isEqualTo(1L);
    assertThat(response.name()).isEqualTo("My Mapping");
    assertThat(response.active()).isTrue();
    assertThat(response.versions()).hasSize(1);
    assertThat(response.versions().get(0).version()).isEqualTo(1);
    assertThat(response.versions().get(0).active()).isTrue();
  }

  @Test
  void getById_notFound_throws() {
    when(mappingRepository.findById(42L)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.getById(42L)).isInstanceOf(MappingNotFoundException.class);
  }

  @Test
  void list_noFilter_returnsAll() {
    Mapping m1 = stubMapping(1L, "M1");
    Mapping m2 = stubMapping(2L, "M2");
    when(mappingRepository.findAll()).thenReturn(List.of(m1, m2));
    // IDs are null because JPA sets them; use isNull() matcher
    when(versionRepository.findByMappingIdOrderByVersionAsc(isNull())).thenReturn(List.of());

    List<MappingResponse> result = service.list(null);
    assertThat(result).hasSize(2);
  }

  @Test
  void list_withSupplierId_filtersResults() {
    Mapping m1 = stubMapping(5L, "M1");
    when(mappingRepository.findBySupplierId(5L)).thenReturn(List.of(m1));
    when(versionRepository.findByMappingIdOrderByVersionAsc(isNull())).thenReturn(List.of());

    List<MappingResponse> result = service.list(5L);
    assertThat(result).hasSize(1);
    assertThat(result.get(0).supplierId()).isEqualTo(5L);
  }

  private static Mapping stubMapping(Long supplierId, String name) {
    Mapping m = new Mapping();
    m.setSupplierId(supplierId);
    m.setName(name);
    m.setActive(true);
    return m;
  }

  private static MappingVersion stubVersion(
      Long mappingId, int version, MappingSpec spec, boolean active) {
    MappingVersion v = new MappingVersion();
    v.setMappingId(mappingId);
    v.setVersion(version);
    v.setSpec(spec);
    v.setActive(active);
    return v;
  }
}
