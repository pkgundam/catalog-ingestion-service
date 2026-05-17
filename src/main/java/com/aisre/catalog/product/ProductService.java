package com.aisre.catalog.product;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Business logic for the product feature. */
@Service
public class ProductService {

  private final ProductRepository productRepository;

  public ProductService(ProductRepository productRepository) {
    this.productRepository = productRepository;
  }

  @Transactional(readOnly = true)
  public ProductSearchResponse search(ProductSearchRequest request) {
    Page<Product> page =
        productRepository.search(
            request.query(),
            request.supplierId(),
            request.categoryId(),
            PageRequest.of(request.page(), request.pageSize()));

    return new ProductSearchResponse(
        page.getContent().stream().map(ProductResponse::from).toList(),
        page.getTotalElements(),
        page.getNumber(),
        page.getSize(),
        page.getTotalPages());
  }

  @Transactional(readOnly = true)
  public ProductResponse getById(String productId) {
    return productRepository
        .findById(productId)
        .map(ProductResponse::from)
        .orElseThrow(() -> new ProductNotFoundException(productId));
  }
}
