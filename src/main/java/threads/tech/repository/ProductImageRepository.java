package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import threads.tech.dto.response.product.ProductDetailRows;
import threads.tech.entity.ProductImage;

import java.util.List;

@Repository
public interface ProductImageRepository extends JpaRepository<ProductImage, Long> {
    @Query("""
    select new threads.tech.dto.response.product.ProductDetailRows$ImageRow(
        pi.productVariant.id, pi.imageUrl, pi.isPrimary)
    from ProductImage pi
    where pi.product.id = :productId
    order by pi.sortOrder, pi.id
    """)
    List<ProductDetailRows.ImageRow> findImageRows(@Param("productId") Long productId);
}
