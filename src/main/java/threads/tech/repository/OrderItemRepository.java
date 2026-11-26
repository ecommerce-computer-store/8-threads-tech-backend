package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import threads.tech.entity.OrderItem;

import java.util.Collection;
import java.util.List;

@Repository
public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    List<OrderItem> findByOrder_Id(Long orderId);

    /** Lấy item của nhiều đơn bằng một truy vấn (tránh N+1 ở danh sách đơn). */
    List<OrderItem> findByOrder_IdIn(Collection<Long> orderIds);
}
