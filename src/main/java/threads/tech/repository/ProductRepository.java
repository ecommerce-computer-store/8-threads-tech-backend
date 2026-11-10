package threads.tech.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import threads.tech.dto.response.product.ProductCardResponse;
import threads.tech.dto.response.product.ProductCardRow;
import threads.tech.entity.Product;

import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    // Lấy danh sách có Category và Brand
    @Override
    @EntityGraph(attributePaths = {"category", "brand"})
    Page<Product> findAll(Pageable pageable);

    // Lấy chi tiết có Category và Brand
    @EntityGraph(attributePaths = {"category", "brand"})
    Optional<Product> findWithDetailsById(Long id);

    @Query("""
    select new threads.tech.dto.response.product.ProductCardRow(
        p.id, p.name, p.slug, b.name, c.name,
        p.shortDescription, p.specifications,
        (select min(pi.imageUrl) from ProductImage pi
          where pi.product = p and pi.productVariant is null and pi.isPrimary = true),
        p.status)
    from Product p
    join p.category c
    left join p.brand b
    where p.status = 'ACTIVE'
    """)
    Slice<ProductCardRow> findCardRows(Pageable pageable);

    long countByStatus(String status);

    @EntityGraph(attributePaths = {"category", "brand"})
    Optional<Product> findBySlugAndStatus(String slug, String status);
}