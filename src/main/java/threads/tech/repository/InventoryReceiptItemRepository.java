package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import threads.tech.entity.InventoryReceiptItem;

@Repository
public interface InventoryReceiptItemRepository extends JpaRepository<InventoryReceiptItem, Long> {
}
