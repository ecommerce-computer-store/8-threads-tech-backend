package threads.tech.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import threads.tech.entity.Product;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    boolean existsByCategoryId(Long categoryId);

    // Lấy danh sách có Category và Brand
    @Override
    @EntityGraph(attributePaths = {"category", "brand"})
    Page<Product> findAll(Pageable pageable);

    // Lọc động (ProductSpecifications) + nạp sẵn Category, Brand để tránh N+1
    @Override
    @EntityGraph(attributePaths = {"category", "brand"})
    Page<Product> findAll(Specification<Product> spec, Pageable pageable);

    // Lấy chi tiết có Category và Brand
    @EntityGraph(attributePaths = {"category", "brand"})
    Optional<Product> findWithDetailsById(Long id);

    long countByStatus(String status);

    @Query("select count(p.id) from Product p where " +
            "(select coalesce(sum(v.stockQuantity), 0) from ProductVariant v " +
            "where v.product = p and v.status = 'ACTIVE') > 5")
    long countProductsInStock();

    @Query("select count(p.id) from Product p where " +
            "(select coalesce(sum(v.stockQuantity), 0) from ProductVariant v " +
            "where v.product = p and v.status = 'ACTIVE') between 1 and 5")
    long countProductsLowStock();

    @Query("select count(p.id) from Product p where " +
            "(select coalesce(sum(v.stockQuantity), 0) from ProductVariant v " +
            "where v.product = p and v.status = 'ACTIVE') = 0")
    long countProductsOutOfStock();

    @EntityGraph(attributePaths = {"category", "brand"})
    Optional<Product> findBySlugAndStatus(String slug, String status);

    @Query(value = """
        SELECT p.*
        FROM products p
        WHERE p.status = 'ACTIVE'
          AND LOWER(CONCAT(p.name, ' ', p.specifications))
              LIKE LOWER(CONCAT('%', :keyword, '%'))
        ORDER BY p.name
        """, nativeQuery = true)
    List<Product> searchActiveByKeyword(@Param("keyword") String keyword, Pageable pageable);
}