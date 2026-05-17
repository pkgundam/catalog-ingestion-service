package com.aisre.catalog.mapping;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Spring Data JPA repository for {@link MappingVersion}. */
public interface MappingVersionRepository extends JpaRepository<MappingVersion, Long> {

  List<MappingVersion> findByMappingIdOrderByVersionAsc(Long mappingId);

  Optional<MappingVersion> findByMappingIdAndActiveTrue(Long mappingId);

  @Modifying(clearAutomatically = true)
  @Query(
      "UPDATE MappingVersion v SET v.active = false WHERE v.mappingId = :mappingId AND v.active ="
          + " true")
  void deactivateAllVersions(Long mappingId);

  @Query("SELECT COALESCE(MAX(v.version), 0) FROM MappingVersion v WHERE v.mappingId = :mappingId")
  int findMaxVersion(Long mappingId);
}
