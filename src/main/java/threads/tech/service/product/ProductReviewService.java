package threads.tech.service.product;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.request.product.CreateProductReviewRequest;
import threads.tech.dto.response.product.ProductReviewResponse;
import threads.tech.entity.OrderItem;
import threads.tech.entity.ProductReview;
import threads.tech.entity.User;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.repository.OrderItemRepository;
import threads.tech.repository.ProductReviewRepository;
import threads.tech.repository.UserRepository;

@Service
@RequiredArgsConstructor
public class ProductReviewService {

    private final UserRepository userRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductReviewRepository productReviewRepository;

    @Transactional
    @CacheEvict(value = {"productDetail", "productReviews"}, allEntries = true)
    public ProductReviewResponse createReview(
            String email, Long productId, CreateProductReviewRequest request) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));

        OrderItem orderItem = orderItemRepository.findById(request.getOrderItemId())
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy sản phẩm trong đơn hàng"));

        if (orderItem.getOrder() == null
                || orderItem.getOrder().getUser() == null
                || !orderItem.getOrder().getUser().getId().equals(user.getId())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST, "Sản phẩm không thuộc đơn hàng của bạn");
        }

        if (orderItem.getProduct() == null
                || !orderItem.getProduct().getId().equals(productId)) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST, "Sản phẩm không thuộc đơn hàng này");
        }

        if (!"DELIVERED".equalsIgnoreCase(orderItem.getOrder().getStatus())
                || orderItem.getOrder().getReceivedAt() == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Chỉ được đánh giá sản phẩm khi đơn hàng đã nhận thành công");
        }

        if (productReviewRepository.existsByOrderItem_Id(orderItem.getId())) {
            throw new BusinessException(
                    ErrorCode.DUPLICATE_RESOURCE, "Sản phẩm trong đơn hàng này đã được đánh giá");
        }

        ProductReview review = ProductReview.builder()
                .product(orderItem.getProduct())
                .user(user)
                .orderItem(orderItem)
                .rating(request.getRating())
                .comment(request.getComment())
                .tags(request.getTags())
                .status("VISIBLE")
                .build();

        review = productReviewRepository.save(review);

        return ProductReviewResponse.builder()
                .id(review.getId())
                .productId(orderItem.getProduct().getId())
                .orderItemId(orderItem.getId())
                .rating(review.getRating())
                .comment(review.getComment())
                .tags(review.getTags())
                .createdAt(review.getCreatedAt())
                .build();
    }
}
