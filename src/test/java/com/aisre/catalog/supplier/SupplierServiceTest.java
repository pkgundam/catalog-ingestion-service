package com.aisre.catalog.supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.aisre.catalog.common.errors.ErrorCode;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class SupplierServiceTest {

  @Mock private SupplierRepository repository;

  @InjectMocks private SupplierService service;

  @Test
  void create_persistsAndReturnsSupplier() {
    when(repository.existsByCode("sup-001")).thenReturn(false);
    Supplier saved = supplierWith("sup-001", "ACME Corp");
    when(repository.save(any())).thenReturn(saved);

    Supplier result = service.create(new SupplierRequest("sup-001", "ACME Corp"));

    assertThat(result.getCode()).isEqualTo("sup-001");
    assertThat(result.getName()).isEqualTo("ACME Corp");
    assertThat(result.isActive()).isTrue();
    verify(repository).save(any(Supplier.class));
  }

  @Test
  void create_throwsOnDuplicateCode() {
    when(repository.existsByCode("dup-code")).thenReturn(true);

    assertThatThrownBy(() -> service.create(new SupplierRequest("dup-code", "Dupe")))
        .isInstanceOf(DuplicateSupplierCodeException.class)
        .satisfies(
            ex -> {
              DuplicateSupplierCodeException dse = (DuplicateSupplierCodeException) ex;
              assertThat(dse.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_SUPPLIER_CODE);
              assertThat(dse.getHttpStatus()).isEqualTo(HttpStatus.CONFLICT);
            });

    verify(repository, never()).save(any());
  }

  @Test
  void list_returnsAllWhenActiveIsNull() {
    List<Supplier> all = List.of(supplierWith("s1", "S1"), supplierWith("s2", "S2"));
    when(repository.findAll()).thenReturn(all);

    List<Supplier> result = service.list(null);

    assertThat(result).hasSize(2);
  }

  @Test
  void list_filtersActiveWhenParamIsTrue() {
    Supplier active = supplierWith("s-active", "Active");
    when(repository.findByActive(true)).thenReturn(List.of(active));

    List<Supplier> result = service.list(true);

    assertThat(result).containsExactly(active);
    verify(repository).findByActive(true);
  }

  @Test
  void list_filtersActiveWhenParamIsFalse() {
    Supplier inactive = supplierWith("s-inactive", "Inactive");
    inactive.setActive(false);
    when(repository.findByActive(false)).thenReturn(List.of(inactive));

    List<Supplier> result = service.list(false);

    assertThat(result).containsExactly(inactive);
    verify(repository).findByActive(false);
  }

  private static Supplier supplierWith(String code, String name) {
    Supplier s = new Supplier();
    s.setCode(code);
    s.setName(name);
    s.setActive(true);
    return s;
  }
}
