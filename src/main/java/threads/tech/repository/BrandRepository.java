package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import threads.tech.entity.Brand;

public interface BrandRepository extends JpaRepository<Brand, Long> {
}