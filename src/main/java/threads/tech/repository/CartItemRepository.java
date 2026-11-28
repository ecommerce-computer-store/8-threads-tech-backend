package threads.tech.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import threads.tech.entity.Cart;
import threads.tech.entity.CartItem;

import java.util.List;
import java.util.Optional;

@Repository
public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    Optional<CartItem> findByCartAndProductVariant(
            Cart cart,
            threads.tech.entity.ProductVariant productVariant
    );

    List<CartItem> findAllByCart(Cart cart);

    Optional<CartItem> findByIdAndCart(Long id, Cart cart);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select ci from CartItem ci
        join fetch ci.productVariant pv
        join fetch pv.product
        where ci.id in :ids and ci.cart = :cart
        """)
    List<CartItem> findSelectedItemsForUpdate(
            @Param("ids") List<Long> ids,
            @Param("cart") Cart cart
    );

    @Query("""
        select ci from CartItem ci
        join fetch ci.productVariant pv
        join fetch pv.product
        where ci.cart = :cart
        order by ci.id
        """)
    List<CartItem> findAllByCartWithProduct(@Param("cart") Cart cart);
}