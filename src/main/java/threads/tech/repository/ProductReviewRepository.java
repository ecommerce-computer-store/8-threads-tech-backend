package threads.tech.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import threads.tech.dto.response.product.ProductDetailResponse;
import threads.tech.dto.response.product.ProductDetailRows;
import threads.tech.entity.ProductReview;

import java.util.List;

public interface ProductReviewRepository extends JpaRepository<ProductReview, Long> {

    boolean existsByOrderItem_Id(Long orderItemId);

    @Query("""
    select new threads.tech.dto.response.product.ProductDetailRows$RatingRow(r.rating, count(r))
    from ProductReview r
    where r.product.id = :productId and r.status = 'VISIBLE'
    group by r.rating
    """)
    List<ProductDetailRows.RatingRow> countByRating(@Param("productId") Long productId);

    @Query("""
    select new threads.tech.dto.response.product.ProductDetailResponse$Review(
        r.id, u.fullName, oi.productName, r.rating, r.comment, r.tags, r.createdAt)
    from ProductReview r
    join r.user u
    join r.orderItem oi
    where r.product.id = :productId and r.status = 'VISIBLE'
    order by r.createdAt desc
    """)
    Slice<ProductDetailResponse.Review> findVisible(@Param("productId") Long productId, Pageable pageable);
}