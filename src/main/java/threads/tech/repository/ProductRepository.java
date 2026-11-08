package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import threads.tech.entity.Product;

public interface ProductRepository extends JpaRepository<Product, Long> {

    boolean existsBySlug(String slug);


    boolean existsBySlugAndIdNot(String slug, Long id);
}