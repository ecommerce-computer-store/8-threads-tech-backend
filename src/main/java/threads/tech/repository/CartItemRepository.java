package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import threads.tech.entity.Cart;
import threads.tech.entity.CartItem;
import threads.tech.entity.ProductVariant;

import java.util.List;
import java.util.Optional;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    Optional<CartItem> findByCartAndProductVariant(
            Cart cart,
            ProductVariant productVariant
    );

    List<CartItem> findAllByCart(Cart cart);

    Optional<CartItem> findByIdAndCart(Long id, Cart cart);
}