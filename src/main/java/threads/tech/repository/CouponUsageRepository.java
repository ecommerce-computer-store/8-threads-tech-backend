package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import threads.tech.entity.CouponUsage;

@Repository
public interface CouponUsageRepository extends JpaRepository<CouponUsage, Long> {
    boolean existsByCoupon_Id(Long couponId);

    long countByCoupon_IdAndUser_IdAndStatusIn(Long couponId, Long userId, java.util.Collection<String> statuses);

    java.util.Optional<CouponUsage> findByOrder_Id(Long orderId);
}
