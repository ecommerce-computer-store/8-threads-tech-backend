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

    /**
     * Ảnh làm snapshot cho dòng đơn hàng: ưu tiên ảnh riêng của biến thể,
     * sau đó ảnh chung của sản phẩm (ảnh chính trước). Dùng Pageable để lấy 1 dòng.
     */
    @Query("""
    select pi.imageUrl from ProductImage pi
    where pi.product.id = :productId
      and (pi.productVariant is null or pi.productVariant.id = :variantId)
    order by case when pi.productVariant.id = :variantId then 0 else 1 end,
             pi.isPrimary desc, pi.sortOrder asc, pi.id asc
    """)
    List<String> findImageUrls(@Param("productId") Long productId,
                               @Param("variantId") Long variantId,
                               org.springframework.data.domain.Pageable pageable);

    /** Tất cả ảnh của nhiều sản phẩm, dùng cho giỏ hàng. LEFT JOIN để giữ cả ảnh chung (không gắn biến thể). */
    @Query("""
    select new threads.tech.dto.response.cart.CartImageRow(pi.product.id, v.id, pi.imageUrl, pi.isPrimary)
    from ProductImage pi left join pi.productVariant v
    where pi.product.id in :productIds
    order by pi.sortOrder, pi.id
    """)
    List<threads.tech.dto.response.cart.CartImageRow> findCartImageRows(
            @Param("productIds") java.util.Collection<Long> productIds);

    /** Ảnh chính (không gắn biến thể) của nhiều sản phẩm: [productId, imageUrl]. Dùng cho trang danh sách. */
    @Query("""
    select pi.product.id, min(pi.imageUrl)
    from ProductImage pi
    where pi.product.id in :productIds
      and pi.productVariant is null
      and pi.isPrimary = true
    group by pi.product.id
    """)
    List<Object[]> findPrimaryImageUrls(@Param("productIds") java.util.Collection<Long> productIds);
}