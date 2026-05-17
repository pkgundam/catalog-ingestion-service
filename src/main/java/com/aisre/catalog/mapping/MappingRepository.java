package com.aisre.catalog.mapping;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository for {@link Mapping}. */
public interface MappingRepository extends JpaRepository<Mapping, Long> {

  List<Mapping> findBySupplierId(Long supplierId);
}
