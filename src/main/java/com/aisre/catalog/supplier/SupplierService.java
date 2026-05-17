package com.aisre.catalog.supplier;

import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Business logic for the supplier feature. */
@Service
public class SupplierService {

  private final SupplierRepository repository;

  public SupplierService(SupplierRepository repository) {
    this.repository = repository;
  }

  @Transactional
  public Supplier create(SupplierRequest request) {
    if (repository.existsByCode(request.code())) {
      throw new DuplicateSupplierCodeException(request.code());
    }
    Supplier supplier = new Supplier();
    supplier.setCode(request.code());
    supplier.setName(request.name());
    supplier.setActive(true);
    try {
      return repository.save(supplier);
    } catch (DataIntegrityViolationException ex) {
      throw new DuplicateSupplierCodeException(request.code());
    }
  }

  @Transactional(readOnly = true)
  public List<Supplier> list(Boolean active) {
    if (active != null) {
      return repository.findByActive(active);
    }
    return repository.findAll();
  }
}
