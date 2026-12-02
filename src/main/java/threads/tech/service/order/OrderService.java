package threads.tech.service.order;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import threads.tech.common.api.PageResponse;
import threads.tech.dto.request.order.CreateOrderRequest;
import threads.tech.dto.response.location.ResolvedLocation;
import threads.tech.dto.response.order.AdminOrderListItemResponse;
import threads.tech.dto.response.order.OrderItemResponse;
import threads.tech.dto.response.order.OrderResponse;
import threads.tech.entity.*;
import threads.tech.exception.AuthenticationRequiredException;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.exception.ResourceNotFoundException;
import threads.tech.repository.*;
import threads.tech.service.LocationService;
import threads.tech.service.audit.AuditService;
import threads.tech.service.coupon.CouponService;
import threads.tech.service.payment.PaymentMethods;
import threads.tech.service.payment.PaymentService;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderService {

    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_PENDING_PAYMENT = "PENDING_PAYMENT";
    private static final String STATUS_CANCELLED = "CANCELLED";
    private static final int MAX_CANCEL_REASON_LENGTH = 1000;

    private static final String PAYMENT_STATUS_PAID = "PAID";
    private static final String PAYMENT_STATUS_REFUND_PENDING = "REFUND_PENDING";
    private static final Set<String> ORDER_STATUSES = Set.of(
            STATUS_PENDING_PAYMENT, STATUS_PENDING, "CONFIRMED", "SHIPPING", "DELIVERED", STATUS_CANCELLED
    );
    private static final Set<String> ADMIN_ORDER_SORT_FIELDS = Set.of(
            "createdAt", "updatedAt", "totalAmount", "orderCode", "id"
    );

    // Cache chứa cờ "còn hàng": chỉ cần xóa khi tồn kho của một biến thể chạm hoặc rời mốc 0
    private static final List<String> STOCK_SENSITIVE_CACHES =
            List.of("productCards", "productCount", "productDetail");

    private final UserRepository userRepository;
    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductVariantRepository productVariantRepository;
    private final ProductImageRepository productImageRepository;
    private final ShippingMethodRepository shippingMethodRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderStatusHistoryRepository orderStatusHistoryRepository;
    private final PaymentRepository paymentRepository;
    private final CacheManager cacheManager;

    private final ApplicationEventPublisher eventPublisher;
    private final PaymentService paymentService;
    private final CouponService couponService;
    private final LocationService locationService;
    private final AuditService auditService;

    public record OrderStatusDto(
            String orderCode,
            String status,
            BigDecimal totalAmount,
            LocalDateTime createdAt
    ) {}

    @Transactional(readOnly = true)
    public Optional<OrderStatusDto> findByCodeOfUser(String orderCode, Long userId) {
        requireUserId(userId);
        return orderRepository.findByOrderCodeAndUser_Id(orderCode, userId)
                .map(this::toOrderStatusDto);
    }

    private void requireUserId(Long userId) {
        if (userId == null) {
            throw new AuthenticationRequiredException();
        }
    }

    private OrderStatusDto toOrderStatusDto(Order order) {
        return new OrderStatusDto(
                order.getOrderCode(),
                order.getStatus(),
                order.getTotalAmount(),
                order.getCreatedAt()
        );
    }

    @Value("${payment.deadline-minutes:15}")
    private int paymentDeadlineMinutes;

    // =========================================================
    // Tạo đơn
    // =========================================================

    @Transactional
    public OrderResponse createOrder(
            String email,
            CreateOrderRequest request
    ) {
        // 1. Nguồn sản phẩm: giỏ hàng HOẶC mua ngay (đúng một trong hai)
        List<Long> cartItemIds = request.getCartItemIds();
        boolean fromCart = cartItemIds != null && !cartItemIds.isEmpty();
        boolean buyNow = request.getBuyNow() != null;

        if (fromCart == buyNow) {
            throw new IllegalArgumentException(
                    "Vui lòng chọn sản phẩm từ giỏ hàng hoặc mua ngay một sản phẩm");
        }

        if (fromCart && new HashSet<>(cartItemIds).size() != cartItemIds.size()) {
            throw new IllegalArgumentException("Danh sách sản phẩm bị trùng");
        }

        String paymentMethod = normalizePaymentMethod(request.getPaymentMethod());

        // 2. Người dùng
        User user = getUser(email);

        // 3. Chuẩn hóa về danh sách dòng đặt hàng
        List<CartItem> cartItems = List.of();   // chỉ có khi đặt từ giỏ
        List<OrderLine> lines;

        if (buyNow) {
            lines = List.of(new OrderLine(
                    request.getBuyNow().getProductVariantId(),
                    request.getBuyNow().getQuantity(),
                    null));
        } else {
            Cart cart = cartRepository.findByUser(user)
                    .orElseThrow(() -> new IllegalArgumentException("Giỏ hàng không tồn tại"));

            cartItems = cartItemRepository.findSelectedItemsForUpdate(cartItemIds, cart);

            if (cartItems.size() != cartItemIds.size()) {
                throw new BusinessException(
                        ErrorCode.ITEM_UNAVAILABLE,
                        "Một số sản phẩm không còn trong giỏ hàng của bạn. "
                                + "Vui lòng tải lại giỏ hàng."
                );
            }

            lines = cartItems.stream()
                    .map(ci -> new OrderLine(
                            ci.getProductVariant().getId(),
                            ci.getQuantity(),
                            ci.getSelectedOptions()))
                    .toList();
        }

        // 4. Phương thức vận chuyển
        ShippingMethod shippingMethod =
                shippingMethodRepository.findByCodeAndStatus(
                        request.getShippingMethodCode().trim(),
                        "ACTIVE"
                ).orElseThrow(() ->
                        new IllegalArgumentException(
                                "Phương thức vận chuyển không hợp lệ"
                        ));

        BigDecimal shippingFee = shippingMethod.getBaseCost();

        if (shippingFee == null || shippingFee.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Phí vận chuyển không hợp lệ");
        }

        List<OrderLine> ordered = new ArrayList<>(lines);
        ordered.sort(Comparator.comparing(OrderLine::variantId));

        BigDecimal subtotal = BigDecimal.ZERO;
        List<OrderItem> orderItems = new ArrayList<>();
        boolean stockBoundaryChanged = false;

        for (OrderLine line : ordered) {

            ProductVariant variant =
                    productVariantRepository.findByIdForUpdate(line.variantId())
                            .orElseThrow(() -> new BusinessException(
                                    ErrorCode.ITEM_UNAVAILABLE,
                                    "Phiên bản sản phẩm không còn tồn tại"
                            ));

            Product product = variant.getProduct();

            if (!"ACTIVE".equalsIgnoreCase(product.getStatus())
                    || !"ACTIVE".equalsIgnoreCase(variant.getStatus())) {
                throw new BusinessException(
                        ErrorCode.ITEM_UNAVAILABLE,
                        "Sản phẩm hiện không còn kinh doanh: " + product.getName()
                );
            }

            Integer quantity = line.quantity();

            if (quantity == null || quantity <= 0) {
                throw new IllegalArgumentException(
                        "Số lượng sản phẩm không hợp lệ"
                );
            }

            int stock = variant.getStockQuantity() == null
                    ? 0
                    : variant.getStockQuantity();

            if (stock < quantity) {
                throw new BusinessException(
                        ErrorCode.INSUFFICIENT_STOCK,
                        stock == 0
                                ? "Sản phẩm đã hết hàng: " + product.getName()
                                : "Sản phẩm " + product.getName()
                                + " chỉ còn " + stock + " trong kho"
                );
            }

            BigDecimal unitPrice = variant.getPrice();

            if (unitPrice == null) {
                throw new BusinessException(
                        ErrorCode.ITEM_UNAVAILABLE,
                        "Sản phẩm chưa có giá: " + product.getName()
                );
            }

            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(quantity));
            subtotal = subtotal.add(lineTotal);

            // Trừ tồn kho (đang giữ khóa dòng nên không bán vượt)
            int remaining = stock - quantity;
            variant.setStockQuantity(remaining);

            if (remaining == 0) {
                stockBoundaryChanged = true;
            }

            orderItems.add(OrderItem.builder()
                    .product(product)
                    .productVariant(variant)
                    .productName(product.getName())
                    .productSku(variant.getSku())
                    .productImageUrl(findItemImageUrl(product.getId(), variant.getId()))
                    .selectedOptions(line.selectedOptions())
                    .unitPrice(unitPrice)
                    .quantity(quantity)
                    .lineTotal(lineTotal)
                    .warrantyMonths(variant.getProduct().getCategory().getWarrantyMonths())
                    .build());
        }

        // 6. Tổng tiền (giảm giá chưa hỗ trợ)
        // Mã khuyến mãi: kiểm tra lại với tạm tính do BE tự tính, khóa dòng coupon
        Coupon coupon = null;
        BigDecimal discount = BigDecimal.ZERO;

        if (request.getCouponCode() != null && !request.getCouponCode().isBlank()) {
            coupon = couponService.lockAndValidate(request.getCouponCode(), user, subtotal);
            discount = CouponService.calculateDiscount(coupon, subtotal);
        }
        BigDecimal total = subtotal.subtract(discount).add(shippingFee);

        boolean onlinePayment = PaymentMethods.isOnline(paymentMethod);

        // Địa chỉ giao: tra tên từ mã, xã phải thuộc tỉnh
        ResolvedLocation location = locationService.resolve(request.getProvinceCode(), request.getWardCode());

        // 7. Tạo đơn
        Order order = Order.builder()
                .orderCode("ORD-" + UUID.randomUUID()
                        .toString().replace("-", "").substring(0, 20)
                        .toUpperCase())
                .user(user)
                .sourceType(buyNow ? "BUY_NOW" : "CART")
                .status(onlinePayment ? STATUS_PENDING_PAYMENT : STATUS_PENDING)
                .paymentMethod(paymentMethod)
                .paymentStatus("UNPAID")
                .paymentDeadline(onlinePayment
                        ? LocalDateTime.now().plusMinutes(paymentDeadlineMinutes)
                        : null)
                .shippingMethod(shippingMethod)
                .shippingMethodCode(shippingMethod.getCode())
                .shippingMethodName(shippingMethod.getName())
                .customerName(request.getCustomerName().trim())
                .customerEmail(request.getCustomerEmail().trim())
                .customerPhone(request.getCustomerPhone().trim())
                .provinceCode(location.provinceCode())
                .province(location.provinceName())
                .wardCode(location.wardCode())
                .ward(location.wardName())
                .district(null)
                .addressLine(request.getAddressLine().trim())
                .subtotalAmount(subtotal)
                .discountAmount(discount)
                .coupon(coupon)
                .couponCode(coupon != null ? coupon.getCode() : null)
                .shippingFee(shippingFee)
                .totalAmount(total)
                .customerNote(blankToNull(request.getCustomerNote()))
                .build();

        Order savedOrder = orderRepository.save(order);

        for (OrderItem item : orderItems) {
            item.setOrder(savedOrder);
        }

        orderItemRepository.saveAll(orderItems);
        if (coupon != null) {
            couponService.recordUsage(coupon, user, savedOrder, discount);
        }

        // 8. Chỉ xóa các dòng giỏ đã đặt thành công
        if (!cartItems.isEmpty()) {
            cartItemRepository.deleteAll(cartItems); // mua ngay: không đụng giỏ
        }

        // 9. Lịch sử trạng thái
        recordHistory(
                savedOrder,
                null,
                savedOrder.getStatus(),
                user,
                onlinePayment
                        ? "Khách hàng đặt hàng, chờ thanh toán " + paymentMethod
                        : "Khách hàng đặt hàng"
        );

        if (!onlinePayment) {
            eventPublisher.publishEvent(OrderEmailEvent.placed(savedOrder.getId()));
        }

        // 10. Cờ "còn hàng" thay đổi thì xóa cache sau khi commit
        if (stockBoundaryChanged) {
            evictStockCachesAfterCommit();
        }

        auditService.log(user, "ORDER", "CREATE_ORDER", "SUCCESS", false,
                "orders", String.valueOf(savedOrder.getId()),
                "Tạo đơn hàng " + savedOrder.getOrderCode() + " (" + savedOrder.getTotalAmount() + "đ)");

        return mapToOrderResponse(savedOrder, orderItems);
    }

    // =========================================================
    // Hủy đơn (khách hàng)
    // =========================================================

    @Transactional
    public OrderResponse cancelOrder(
            String email,
            String orderCode,
            String reason
    ) {
        User user = getUser(email);

        // Khóa dòng đơn: hai request hủy đồng thời chỉ có một request hoàn kho
        Order order = orderRepository
                .findByOrderCodeAndUserIdForUpdate(orderCode, user.getId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(ErrorCode.ORDER_NOT_FOUND));

        List<OrderItem> items = orderItemRepository.findByOrder_Id(order.getId());

        // Idempotent: đã hủy rồi thì trả lại kết quả hiện tại
        if (STATUS_CANCELLED.equals(order.getStatus())) {
            return mapToOrderResponse(order, items);
        }

        // Khách được tự hủy khi shop chưa xác nhận: PENDING và PENDING_PAYMENT
        if (!STATUS_PENDING.equals(order.getStatus())) {
            throw new BusinessException(ErrorCode.ORDER_NOT_CANCELLABLE,
                    "Đơn hàng đã được xác nhận hoặc đang xử lý nên không thể tự hủy. "
                            + "Vui lòng liên hệ 8Threads để được hỗ trợ.");
        }

        cancelLockedOrder(order, items, user, normalizeReason(reason));
        auditService.log(user, "ORDER", "CANCEL_ORDER", "WARNING", true,
                "orders", String.valueOf(order.getId()),
                "Hủy đơn hàng " + order.getOrderCode() + (reason != null && !reason.isBlank() ? ": " + reason.trim() : ""));

        return mapToOrderResponse(order, items);
    }

    /**
     * Khách bấm "Đã nhận hàng". Bấm lại khi đã xác nhận thì trả kết quả hiện tại.
     */
    @Transactional
    public OrderResponse confirmReceived(String email, String orderCode) {
        User user = getUser(email);

        Order order = orderRepository
                .findByOrderCodeAndUserIdForUpdate(orderCode, user.getId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(ErrorCode.ORDER_NOT_FOUND));

        List<OrderItem> items = orderItemRepository.findByOrder_Id(order.getId());

        if (OrderReceiptPolicy.isReceived(order)) {
            return mapToOrderResponse(order, items);
        }

        if (!OrderReceiptPolicy.canConfirmReceived(order)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "Chỉ xác nhận đã nhận hàng khi đơn đã được giao");
        }

        order.setReceivedAt(LocalDateTime.now());
        recordHistory(order, order.getStatus(), order.getStatus(), user, "Khách xác nhận đã nhận hàng");
        auditService.log(user, "ORDER", "CONFIRM_RECEIVED", "SUCCESS", false,
                "orders", String.valueOf(order.getId()),
                "Khách xác nhận đã nhận đơn hàng " + order.getOrderCode());

        return mapToOrderResponse(order, items);
    }

    // =========================================================
    // Truy vấn
    // =========================================================

    @Transactional(readOnly = true)
    public List<OrderResponse> getMyOrders(String email) {

        User user = getUser(email);

        List<Order> orders =
                orderRepository.findByUser_IdOrderByCreatedAtDesc(user.getId());

        if (orders.isEmpty()) {
            return List.of();
        }

        // Một truy vấn lấy item của tất cả đơn (tránh N+1)
        List<Long> orderIds = orders.stream().map(Order::getId).toList();

        Map<Long, List<OrderItem>> itemsByOrder =
                orderItemRepository.findByOrder_IdIn(orderIds).stream()
                        .collect(Collectors.groupingBy(
                                item -> item.getOrder().getId()
                        ));

        return orders.stream()
                .map(order -> mapToOrderResponse(
                        order,
                        itemsByOrder.getOrDefault(order.getId(), List.of())
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderDetail(String email, String orderCode) {

        User user = getUser(email);

        Order order = orderRepository
                .findByOrderCodeAndUser_Id(orderCode, user.getId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(ErrorCode.ORDER_NOT_FOUND));

        return mapToOrderResponse(
                order,
                orderItemRepository.findByOrder_Id(order.getId())
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminOrderListItemResponse> getAdminOrders(
            int page, int size, String sortBy, String sortDirection, String search, String status
    ) {
        if (page < 0 || size < 1 || size > 100) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "Trang phải từ 0 trở lên và kích thước trang từ 1 đến 100");
        }

        String normalizedSort = sortBy == null || sortBy.isBlank() ? "createdAt" : sortBy.trim();
        if (!ADMIN_ORDER_SORT_FIELDS.contains(normalizedSort)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "sortBy chỉ hỗ trợ createdAt, updatedAt, totalAmount, orderCode hoặc id");
        }

        Sort.Direction direction;
        try {
            direction = Sort.Direction.fromString(
                    sortDirection == null || sortDirection.isBlank() ? "desc" : sortDirection
            );
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "sortDirection chỉ được ASC hoặc DESC");
        }

        String normalizedStatus = normalizeOptionalOrderStatus(status);
        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, normalizedSort));
        Page<Order> result = orderRepository.findAll(
                buildAdminOrderSpecification(search, normalizedStatus),
                pageable
        );

        return new PageResponse<>(
                result.getContent().stream().map(this::mapToAdminOrderListItem).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isLast()
        );
    }

    @Transactional(readOnly = true)
    public OrderResponse getAdminOrderDetail(String orderCode) {
        Order order = orderRepository.findByOrderCode(orderCode)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.ORDER_NOT_FOUND));
        return mapToOrderResponse(order, orderItemRepository.findByOrder_Id(order.getId()));
    }

    @Transactional
    public OrderResponse updateAdminOrderStatus(String adminEmail, String orderCode, String rawStatus, String rawNote) {
        User admin = getUser(adminEmail);
        Order order = orderRepository.findByOrderCodeForUpdate(orderCode)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.ORDER_NOT_FOUND));
        String newStatus = normalizeOrderStatus(rawStatus);
        String oldStatus = order.getStatus();

        if (newStatus.equals(oldStatus)) {
            return mapToOrderResponse(order, orderItemRepository.findByOrder_Id(order.getId()));
        }

        String note = blankToNull(rawNote);
        if (!isAllowedAdminTransition(oldStatus, newStatus)) {
            throw new BusinessException(ErrorCode.ORDER_STATUS_TRANSITION_INVALID,
                    "Không thể chuyển trạng thái đơn hàng từ " + oldStatus + " sang " + newStatus);
        }

        if (STATUS_CANCELLED.equals(newStatus)) {
            if (note == null) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST, "Vui lòng nhập lý do hủy đơn hàng");
            }
            cancelLockedOrder(order, orderItemRepository.findByOrder_Id(order.getId()), admin, note);
        } else {
            if ("DELIVERED".equals(newStatus)) {
                if (PaymentMethods.COD.equals(order.getPaymentMethod())) {
                    order.setPaymentStatus(PAYMENT_STATUS_PAID);
                } else if (!PAYMENT_STATUS_PAID.equals(order.getPaymentStatus())) {
                    throw new BusinessException(ErrorCode.ORDER_STATUS_TRANSITION_INVALID,
                            "Chỉ có thể xác nhận đã giao sau khi đơn hàng được thanh toán");
                }
            }

            order.setStatus(newStatus);

            // Shop giao xong: chỉ ghi thời điểm giao.
            // receivedAt do khách bấm "Đã nhận hàng" hoặc OrderAutoReceiveJob ghi sau 3 ngày.
            if ("DELIVERED".equals(newStatus) && order.getDeliveredAt() == null) {
                order.setDeliveredAt(LocalDateTime.now());
            }

            recordHistory(order, oldStatus, newStatus, admin, note);
        }

        return mapToOrderResponse(order, orderItemRepository.findByOrder_Id(order.getId()));
    }

    private Specification<Order> buildAdminOrderSpecification(String search, String status) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("orderCode")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("customerName")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("customerEmail")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("customerPhone")), pattern)
                ));
            }
            if (status != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), status));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private AdminOrderListItemResponse mapToAdminOrderListItem(Order order) {
        return AdminOrderListItemResponse.builder()
                .id(order.getId())
                .orderCode(order.getOrderCode())
                .createdAt(order.getCreatedAt())
                .status(order.getStatus())
                .paymentMethod(order.getPaymentMethod())
                .paymentStatus(order.getPaymentStatus())
                .customerName(order.getCustomerName())
                .customerEmail(order.getCustomerEmail())
                .customerPhone(order.getCustomerPhone())
                .totalAmount(order.getTotalAmount())
                .build();
    }

    private String normalizeOptionalOrderStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return null;
        }
        return normalizeOrderStatus(rawStatus);
    }

    private String normalizeOrderStatus(String rawStatus) {
        String status = rawStatus == null ? "" : rawStatus.trim().toUpperCase(Locale.ROOT);
        if (!ORDER_STATUSES.contains(status)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Trạng thái đơn hàng không hợp lệ");
        }
        return status;
    }

    private boolean isAllowedAdminTransition(String current, String target) {
        return switch (current) {
            case STATUS_PENDING_PAYMENT -> STATUS_CANCELLED.equals(target);
            case STATUS_PENDING -> "CONFIRMED".equals(target) || STATUS_CANCELLED.equals(target);
            case "CONFIRMED" -> "SHIPPING".equals(target) || STATUS_CANCELLED.equals(target);
            case "SHIPPING" -> "DELIVERED".equals(target);
            default -> false;
        };
    }

    // =========================================================
    // Helper
    // =========================================================

    private User getUser(String email) {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("Không tìm thấy người dùng"));
    }

    /** Bỏ trống = COD. Phương thức online phải được cấu hình khóa cổng mới cho chọn. */
    private String normalizePaymentMethod(String raw) {
        if (raw == null || raw.isBlank()) {
            return PaymentMethods.COD;
        }

        String method = raw.trim().toUpperCase();

        if (!PaymentMethods.isKnown(method)) {
            throw new BusinessException(
                    ErrorCode.PAYMENT_METHOD_NOT_SUPPORTED,
                    "Phương thức thanh toán không hợp lệ."
            );
        }

        if (!paymentService.isAvailable(method)) {
            throw new BusinessException(
                    ErrorCode.PAYMENT_METHOD_NOT_SUPPORTED,
                    "Phương thức thanh toán này tạm thời chưa khả dụng. "
                            + "Vui lòng chọn phương thức khác."
            );
        }

        return method;
    }

    @Transactional
    public boolean expireUnpaidOrder(Long orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);

        // Kiểm tra LẠI sau khi khóa: có thể IPN vừa ghi nhận thanh toán xong
        if (order == null
                || !STATUS_PENDING_PAYMENT.equals(order.getStatus())
                || order.getPaymentDeadline() == null
                || order.getPaymentDeadline().isAfter(LocalDateTime.now())) {
            return false;
        }

        List<OrderItem> items = orderItemRepository.findByOrder_Id(order.getId());
        cancelLockedOrder(order, items, null, "Quá hạn thanh toán, hệ thống tự hủy");
        return true;
    }

    /** Dùng chung cho khách hủy và job hủy. Gọi khi ĐÃ khóa dòng đơn. changedBy = null là hệ thống. */
    private void cancelLockedOrder(Order order, List<OrderItem> items, User changedBy, String reason) {
        boolean stockBoundaryChanged = false;

        if (order.getStockReleasedAt() == null) {
            // Khóa biến thể theo thứ tự id tăng dần (giống lúc tạo đơn) để tránh deadlock
            List<OrderItem> sorted = new ArrayList<>(items);
            sorted.sort(Comparator.comparing(
                    (OrderItem item) -> item.getProductVariant().getId()
            ));

            for (OrderItem item : sorted) {
                ProductVariant variant = productVariantRepository
                        .findByIdForUpdate(item.getProductVariant().getId())
                        .orElse(null);

                if (variant == null) {
                    continue; // biến thể đã bị xóa khỏi hệ thống
                }

                int stock = variant.getStockQuantity() == null
                        ? 0
                        : variant.getStockQuantity();

                if (stock == 0 && item.getQuantity() > 0) {
                    stockBoundaryChanged = true; // hết hàng -> có hàng lại, phải xóa cache
                }

                variant.setStockQuantity(stock + item.getQuantity());
            }

            order.setStockReleasedAt(LocalDateTime.now());
        }

        // Link thanh toán còn mở thì vô hiệu: IPN đến sau sẽ thành REFUND_REQUIRED
        paymentRepository.markPendingAs(order.getId(), "CANCELLED");

        // Đã trả online rồi mới hủy: tiền phải được hoàn
        if (PAYMENT_STATUS_PAID.equals(order.getPaymentStatus())) {
            order.setPaymentStatus(PAYMENT_STATUS_REFUND_PENDING);
        }

        String oldStatus = order.getStatus();
        couponService.releaseForOrder(order); // trả lại lượt dùng mã
        order.setStatus(STATUS_CANCELLED);
        order.setCancelledAt(LocalDateTime.now());
        order.setCancelReason(reason);

        recordHistory(order, oldStatus, STATUS_CANCELLED, changedBy, reason);

        if (stockBoundaryChanged) {
            evictStockCachesAfterCommit();
        }
    }

    private String findItemImageUrl(Long productId, Long variantId) {
        List<String> urls = productImageRepository.findImageUrls(
                productId,
                variantId,
                PageRequest.of(0, 1)
        );

        return urls.isEmpty() ? null : urls.get(0);
    }

    private void recordHistory(
            Order order,
            String oldStatus,
            String newStatus,
            User changedBy,
            String note
    ) {
        orderStatusHistoryRepository.save(
                OrderStatusHistory.builder()
                        .order(order)
                        .oldStatus(oldStatus)
                        .newStatus(newStatus)
                        .changedBy(changedBy)
                        .note(note)
                        .build()
        );
    }

    private String normalizeReason(String reason) {
        String value = blankToNull(reason);

        if (value == null) {
            throw new IllegalArgumentException("Vui lòng chọn lý do hủy đơn");
        }

        return value.length() > MAX_CANCEL_REASON_LENGTH
                ? value.substring(0, MAX_CANCEL_REASON_LENGTH)
                : value;
    }

    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }

        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * Xóa cache có cờ "còn hàng" SAU khi giao dịch commit.
     * Nếu xóa trước commit, request khác có thể nạp lại dữ liệu cũ vào cache.
     */
    private void evictStockCachesAfterCommit() {
        Runnable evict = () -> {
            for (String name : STOCK_SENSITIVE_CACHES) {
                Cache cache = cacheManager.getCache(name);

                if (cache != null) {
                    cache.clear();
                }
            }
        };

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            evict.run();
                        }
                    }
            );
        } else {
            evict.run();
        }
    }

    /** Đơn online đang chờ thanh toán và chưa quá hạn: khách còn bấm "Thanh toán" được. */
    private boolean isPayable(Order order) {
        return STATUS_PENDING_PAYMENT.equals(order.getStatus())
                && PaymentMethods.isOnline(order.getPaymentMethod())
                && order.getPaymentDeadline() != null
                && LocalDateTime.now().isBefore(order.getPaymentDeadline());
    }

    private OrderResponse mapToOrderResponse(Order order, List<OrderItem> items) {

        List<OrderItemResponse> itemResponses = items.stream()
                .map(item -> OrderItemResponse.builder()
                        .id(item.getId())
                        .productId(item.getProduct().getId())
                        .productVariantId(item.getProductVariant().getId())
                        .productName(item.getProductName())
                        .productSku(item.getProductSku())
                        .productImageUrl(item.getProductImageUrl())
                        .selectedOptions(item.getSelectedOptions())
                        .unitPrice(item.getUnitPrice())
                        .quantity(item.getQuantity())
                        .lineTotal(item.getLineTotal())
                        .build())
                .toList();

        String deliveryAddress = java.util.stream.Stream.of(
                        order.getAddressLine(), order.getWard(), order.getDistrict(), order.getProvince())
                .filter(s -> s != null && !s.isBlank())
                .collect(Collectors.joining(", "));

        return OrderResponse.builder()
                .id(order.getId())
                .orderCode(order.getOrderCode())
                .status(order.getStatus())
                .paymentMethod(order.getPaymentMethod())
                .paymentStatus(order.getPaymentStatus())
                .canCancel(STATUS_PENDING.equals(order.getStatus()))
                .canPay(isPayable(order))
                .statusLabel(OrderReceiptPolicy.statusLabel(order))
                .deliveredAt(order.getDeliveredAt())
                .receivedAt(order.getReceivedAt())
                .received(OrderReceiptPolicy.isReceived(order))
                .canConfirmReceived(OrderReceiptPolicy.canConfirmReceived(order))
                .autoReceiveAt(OrderReceiptPolicy.autoReceiveAt(order))
                .paymentDeadline(order.getPaymentDeadline())
                .customerName(order.getCustomerName())
                .customerEmail(order.getCustomerEmail())
                .customerPhone(order.getCustomerPhone())
                .province(order.getProvince())
                .district(order.getDistrict())
                .ward(order.getWard())
                .addressLine(order.getAddressLine())
                .deliveryAddress(deliveryAddress)
                .shippingMethodCode(order.getShippingMethodCode())
                .shippingMethodName(order.getShippingMethodName())
                .subtotalAmount(order.getSubtotalAmount())
                .discountAmount(order.getDiscountAmount())
                .shippingFee(order.getShippingFee())
                .totalAmount(order.getTotalAmount())
                .customerNote(order.getCustomerNote())
                .cancelReason(order.getCancelReason())
                .createdAt(order.getCreatedAt())
                .cancelledAt(order.getCancelledAt())
                .items(itemResponses)
                .build();
    }

    /** Một dòng đặt hàng, dùng chung cho đặt từ giỏ và mua ngay */
    private record OrderLine(Long variantId, Integer quantity, String selectedOptions) {}
}
