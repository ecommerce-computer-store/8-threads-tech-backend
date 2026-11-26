package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import threads.tech.entity.ShippingMethod;

import java.util.List;
import java.util.Optional;

@Repository
public interface ShippingMethodRepository
        extends JpaRepository<ShippingMethod, Long> {

    Optional<ShippingMethod> findByCodeAndStatus(
            String code,
            String status
    );

    List<ShippingMethod> findByStatusOrderByBaseCostAscIdAsc(String status);
}
