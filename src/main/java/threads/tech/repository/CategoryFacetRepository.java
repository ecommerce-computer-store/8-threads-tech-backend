package threads.tech.repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import threads.tech.dto.response.product.CategoryFacetItem;
import threads.tech.entity.Category;

import java.util.List;

public interface CategoryFacetRepository extends Repository<Category, Long> {

    @Query("""
        select new threads.tech.dto.response.product.CategoryFacetItem(
            c.id, c.name, c.slug, count(p.id))
        from Category c
        left join Product p on p.category = c and p.status = 'ACTIVE'
        where c.parent.id = :parentId
          and c.status = 'ACTIVE'
        group by c.id, c.name, c.slug
        order by c.id
        """)
    List<CategoryFacetItem> findChildren(@Param("parentId") Long parentId);

    @Query("""
        select new threads.tech.dto.response.product.CategoryFacetItem(
            c.id, c.name, c.slug, count(p.id))
        from Category c
        left join Product p on p.category = c and p.status = 'ACTIVE'
        where c.parent is not null
          and c.status = 'ACTIVE'
        group by c.id, c.name, c.slug
        order by c.id
        """)
    List<CategoryFacetItem> findAllChildren();

    @Query("""
        select count(p.id)
        from Product p
        join p.category c
        where p.status = 'ACTIVE'
          and (c.id = :parentId or c.parent.id = :parentId)
        """)
    long countInTree(@Param("parentId") Long parentId);

    @Query("select count(p.id) from Product p where p.status = 'ACTIVE'")
    long countAllActive();
}