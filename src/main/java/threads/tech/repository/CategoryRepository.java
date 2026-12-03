
package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import threads.tech.entity.Category;

import java.util.List;

public interface CategoryRepository
        extends JpaRepository<Category, Long> {

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    // Lấy danh sách danh mục cha
    List<Category> findByParentIsNullAndStatus(String status);

    // Lấy danh sách danh mục con
    List<Category> findByParent_IdAndStatus(
            Long parentId,
            String status
    );

}
