package com.aisre.catalog.product;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data JPA repository for {@link Product}. */
public interface ProductRepository extends JpaRepository<Product, String> {

  @Query(
      "SELECT p FROM Product p WHERE"
          + " (:query IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', CAST(:query AS string), '%')))"
          + " AND (:supplierId IS NULL OR p.supplierId = :supplierId)"
          + " AND (:categoryId IS NULL OR p.categoryId = :categoryId)")
  Page<Product> search(
      @Param("query") String query,
      @Param("supplierId") Long supplierId,
      @Param("categoryId") String categoryId,
      Pageable pageable);
}
