package com.aisre.catalog.mapping;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository for {@link MappingVersion}. */
public interface MappingVersionRepository extends JpaRepository<MappingVersion, Long> {

  List<MappingVersion> findByMappingIdOrderByVersionAsc(Long mappingId);

  Optional<MappingVersion> findByMappingIdAndActiveTrue(Long mappingId);
}
