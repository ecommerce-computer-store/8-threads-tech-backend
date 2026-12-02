package threads.tech.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import threads.tech.dto.response.product.VariantRow;
import threads.tech.entity.ProductVariant;

import java.util.List;
import java.util.Optional;

public interface ProductVariantRepository
        extends JpaRepository<ProductVariant, Long> {

    boolean existsBySku(String sku);

    boolean existsBySkuAndIdNot(String sku, Long id);

    List<ProductVariant> findByProductIdIn(List<Long> productIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select v from ProductVariant v
        join fetch v.product p
        where v.id = :id
        """)
    Optional<ProductVariant> findByIdForUpdate(@Param("id") Long id);

    @Query("""
        select new threads.tech.dto.response.product.VariantRow(
            v.product.id, v.id, v.price, v.compareAtPrice,
            v.stockQuantity, v.attributes)
        from ProductVariant v
        where v.product.id in :ids and v.status = 'ACTIVE'
        order by v.price asc, v.id asc
        """)
    List<VariantRow> findVariantRows(@Param("ids") List<Long> ids);

    long countByStatusAndStockQuantityLessThan(String status, Integer threshold);

    boolean existsByIdAndStatusAndStockQuantityGreaterThan(
            Long id,
            String status,
            Integer stockQuantity
    );
}