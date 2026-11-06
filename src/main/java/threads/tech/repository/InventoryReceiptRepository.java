package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import threads.tech.entity.InventoryReceipt;

@Repository
public interface InventoryReceiptRepository extends JpaRepository<InventoryReceipt, Long> {
}
