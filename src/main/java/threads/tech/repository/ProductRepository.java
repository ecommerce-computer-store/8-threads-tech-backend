
package threads.tech.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.query.Param;
import threads.tech.dto.response.product.ProductCardRow;
import threads.tech.entity.Product;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    boolean existsByCategoryId(Long categoryId);

    // Lấy danh sách có Category và Brand
    @Override
    @EntityGraph(attributePaths = {"category", "brand"})
    Page<Product> findAll(Pageable pageable);

    // Lấy chi tiết có Category và Brand
    @EntityGraph(attributePaths = {"category", "brand"})
    Optional<Product> findWithDetailsById(Long id);

    @Query(
            value = """
            select new threads.tech.dto.response.product.ProductCardRow(
                p.id,
                p.name,
                p.slug,
                b.name,
                c.name,
                p.shortDescription,
                p.specifications,
                (
                    select min(pi.imageUrl)
                    from ProductImage pi
                    where pi.product = p
                      and pi.productVariant is null
                      and pi.isPrimary = true
                ),
                p.status
            )
            from Product p
            join p.category c
            left join p.brand b
            where p.status = 'ACTIVE'

              and (
                  :search is null
                  or lower(p.name) like lower(concat('%', :search, '%'))
                  or lower(p.slug) like lower(concat('%', :search, '%'))
                  or lower(coalesce(p.shortDescription, ''))
                     like lower(concat('%', :search, '%'))
              )

              and (
                   :categoryId is null
                   or c.id = :categoryId
                   or c.parent.id = :categoryId
              )

              and (
                  :layout is null
                  or function(
                      'find_in_set',
                      lower(function(
                          'json_unquote',
                          function('json_extract', p.specifications, '$.layout')
                      )),
                      lower(:layout)
                  ) > 0
              )

              and (
                  :connectionType is null
                  or lower(function(
                      'json_unquote',
                      function('json_extract', p.specifications, '$.connection')
                  )) = lower(:connectionType)
              )

              and (
                  :switchType is null
                  or lower(function(
                      'json_unquote',
                      function('json_extract', p.specifications, '$.switchType')
                  )) = lower(:switchType)

                  or exists (
                      select v.id
                      from ProductVariant v
                      where v.product = p
                        and v.status = 'ACTIVE'
                        and lower(function(
                            'json_unquote',
                            function('json_extract', v.attributes, '$.switch')
                        )) like lower(concat('%', :switchType, '%'))
                  )
              )

              and (
                  (:minPrice is null and :maxPrice is null)
                  or exists (
                      select v.id
                      from ProductVariant v
                      where v.product = p
                        and v.status = 'ACTIVE'
                        and (:minPrice is null or v.price >= :minPrice)
                        and (:maxPrice is null or v.price <= :maxPrice)
                  )
              )

              and (
                  :inStock is null

                  or (
                      :inStock = true
                      and exists (
                          select v.id
                          from ProductVariant v
                          where v.product = p
                            and v.status = 'ACTIVE'
                            and v.stockQuantity > 0
                      )
                  )

                  or (
                      :inStock = false
                      and not exists (
                          select v.id
                          from ProductVariant v
                          where v.product = p
                            and v.status = 'ACTIVE'
                            and v.stockQuantity > 0
                      )
                  )
              )

            order by

              case
                  when :sortBy = 'price'
                   and :sortDirection = 'asc'
                  then (
                      select min(v.price)
                      from ProductVariant v
                      where v.product = p
                        and v.status = 'ACTIVE'
                  )
              end asc,

              case
                  when :sortBy = 'price'
                   and :sortDirection = 'desc'
                  then (
                      select min(v.price)
                      from ProductVariant v
                      where v.product = p
                        and v.status = 'ACTIVE'
                  )
              end desc,

              case
                  when :sortBy = 'name'
                   and :sortDirection = 'asc'
                  then p.name
              end asc,

              case
                  when :sortBy = 'name'
                   and :sortDirection = 'desc'
                  then p.name
              end desc,

              case
                  when :sortBy = 'viewCount'
                   and :sortDirection = 'asc'
                  then p.viewCount
              end asc,

              case
                  when :sortBy = 'viewCount'
                   and :sortDirection = 'desc'
                  then p.viewCount
              end desc,

              case
                  when :sortBy = 'createdAt'
                   and :sortDirection = 'asc'
                  then p.createdAt
              end asc,

              case
                  when :sortBy = 'createdAt'
                   and :sortDirection = 'desc'
                  then p.createdAt
              end desc,

              case
                  when :sortBy = 'id'
                   and :sortDirection = 'asc'
                  then p.id
              end asc,

              case
                  when :sortBy = 'id'
                   and :sortDirection = 'desc'
                  then p.id
              end desc,

              p.createdAt desc,
              p.id desc
            """,

            countQuery = """
            select count(p.id)
            from Product p
            join p.category c
            where p.status = 'ACTIVE'

              and (
                  :categoryId is null
                  or c.id = :categoryId
                  or c.parent.id = :categoryId
              )

              and (
                  :search is null
                  or lower(p.name) like lower(concat('%', :search, '%'))
                  or lower(p.slug) like lower(concat('%', :search, '%'))
                  or lower(coalesce(p.shortDescription, ''))
                     like lower(concat('%', :search, '%'))
              )

              and (
                  :layout is null
                  or function(
                      'find_in_set',
                      lower(function(
                          'json_unquote',
                          function('json_extract', p.specifications, '$.layout')
                      )),
                      lower(:layout)
                  ) > 0
              )

              and (
                  :connectionType is null
                  or lower(function(
                      'json_unquote',
                      function('json_extract', p.specifications, '$.connection')
                  )) = lower(:connectionType)
              )

              and (
                  :switchType is null
                  or lower(function(
                      'json_unquote',
                      function('json_extract', p.specifications, '$.switchType')
                  )) = lower(:switchType)

                  or exists (
                      select v.id
                      from ProductVariant v
                      where v.product = p
                        and v.status = 'ACTIVE'
                        and lower(function(
                            'json_unquote',
                            function('json_extract', v.attributes, '$.switch')
                        )) like lower(concat('%', :switchType, '%'))
                  )
              )

              and (
                  (:minPrice is null and :maxPrice is null)
                  or exists (
                      select v.id
                      from ProductVariant v
                      where v.product = p
                        and v.status = 'ACTIVE'
                        and (:minPrice is null or v.price >= :minPrice)
                        and (:maxPrice is null or v.price <= :maxPrice)
                  )
              )

              and (
                  :inStock is null

                  or (
                      :inStock = true
                      and exists (
                          select v.id
                          from ProductVariant v
                          where v.product = p
                            and v.status = 'ACTIVE'
                            and v.stockQuantity > 0
                      )
                  )

                  or (
                      :inStock = false
                      and not exists (
                          select v.id
                          from ProductVariant v
                          where v.product = p
                            and v.status = 'ACTIVE'
                            and v.stockQuantity > 0
                      )
                  )
              )
            """
    )
    Page<ProductCardRow> findCardRowsFiltered(
            @Param("search") String search,
            @Param("categoryId") Long categoryId,
            @Param("minPrice") BigDecimal minPrice,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("layout") String layout,
            @Param("connectionType") String connectionType,
            @Param("switchType") String switchType,
            @Param("inStock") Boolean inStock,
            @Param("sortBy") String sortBy,
            @Param("sortDirection") String sortDirection,
            Pageable pageable
    );

    long countByStatus(String status);

    @Query("select count(p.id) from Product p where " +
            "(select coalesce(sum(v.stockQuantity), 0) from ProductVariant v " +
            "where v.product = p and v.status = 'ACTIVE') > 5")
    long countProductsInStock();

    @Query("select count(p.id) from Product p where " +
            "(select coalesce(sum(v.stockQuantity), 0) from ProductVariant v " +
            "where v.product = p and v.status = 'ACTIVE') between 1 and 5")
    long countProductsLowStock();

    @Query("select count(p.id) from Product p where " +
            "(select coalesce(sum(v.stockQuantity), 0) from ProductVariant v " +
            "where v.product = p and v.status = 'ACTIVE') = 0")
    long countProductsOutOfStock();

    @EntityGraph(attributePaths = {"category", "brand"})
    Optional<Product> findBySlugAndStatus(String slug, String status);

    @Query(value = """
        SELECT p.*
        FROM products p
        WHERE p.status = 'ACTIVE'
          AND LOWER(CONCAT(p.name, ' ', p.specifications))
              LIKE LOWER(CONCAT('%', :keyword, '%'))
        ORDER BY p.name
        """, nativeQuery = true)
    List<Product> searchActiveByKeyword(@Param("keyword") String keyword, Pageable pageable);
}
