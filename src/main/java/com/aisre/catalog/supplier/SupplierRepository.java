package com.aisre.catalog.supplier;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository for {@link Supplier}. */
public interface SupplierRepository extends JpaRepository<Supplier, Long> {

  boolean existsByCode(String code);

  List<Supplier> findByActive(boolean active);
}
