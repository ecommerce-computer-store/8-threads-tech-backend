package threads.tech.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.request.user.UpdateProfileRequest;
import threads.tech.dto.request.user.UserAddressRequest;
import threads.tech.dto.response.UserAddressResponse;
import threads.tech.dto.response.UserProfileResponse;
import threads.tech.dto.response.user.UserOrderResponse;
import threads.tech.entity.Order;
import threads.tech.entity.OrderItem;
import threads.tech.entity.User;
import threads.tech.entity.UserAddress;
import threads.tech.repository.OrderItemRepository;
import threads.tech.repository.OrderRepository;
import threads.tech.repository.UserAddressRepository;
import threads.tech.repository.UserRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserProfileService {

    private final UserRepository userRepository;
    private final UserAddressRepository addressRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;

    /**
     * Lấy thông tin hiển thị cho trang Hồ sơ cá nhân
     */
    @Transactional(readOnly = true)
    public UserProfileResponse getMyProfile(String email) {
        User user = getUserByEmail(email);

        // Lấy địa chỉ mặc định hiển thị ở block bên dưới
        UserProfileResponse.DefaultAddressSummary defaultAddress = addressRepository
                .findByUser_IdAndIsDefaultTrue(user.getId())
                .map(this::mapToDefaultAddress)
                .orElse(null);

        // Lấy đơn hàng mới nhất
        UserOrderResponse latestOrder = orderRepository
                .findFirstByUser_IdOrderByCreatedAtDesc(user.getId())
                .map(this::mapToOrderResponse)
                .orElse(null);

        return UserProfileResponse.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .dateOfBirth(user.getDateOfBirth())
                .gender(user.getGender())
                .receiveNewsletter(user.getReceiveNewsletter())
                .defaultAddress(defaultAddress)
                .latestOrder(latestOrder)
                .build();
    }

    /**
     * Cập nhật thông tin khi bấm nút "LƯU THAY ĐỔI"
     */
    @Transactional
    public UserProfileResponse updateProfile(String email, UpdateProfileRequest request) {
        User user = getUserByEmail(email);

        if (request.getPhone() != null && !request.getPhone().isBlank()
                && userRepository.existsByPhoneAndIdNot(request.getPhone().trim(), user.getId())) {
            throw new IllegalArgumentException("Số điện thoại này đã được sử dụng bởi tài khoản khác.");
        }

        user.setFullName(request.getFullName().trim());
        if (request.getPhone() != null) {
            user.setPhone(request.getPhone().trim());
        }
        user.setDateOfBirth(request.getDateOfBirth());
        user.setGender(request.getGender());
        user.setReceiveNewsletter(Boolean.TRUE.equals(request.getReceiveNewsletter()));

        userRepository.save(user);
        return getMyProfile(email);
    }

    /**
     * Lấy danh sách sổ địa chỉ của người dùng
     */
    @Transactional(readOnly = true)
    public List<UserAddressResponse> getMyAddresses(String email) {
        User user = getUserByEmail(email);
        return addressRepository.findAllByUser_IdOrderByIsDefaultDescCreatedAtAsc(user.getId())
                .stream()
                .map(this::mapToUserAddressResponse)
                .toList();
    }

    /**
     * Thêm địa chỉ mới
     */
    @Transactional
    public UserAddressResponse createAddress(String email, UserAddressRequest request) {
        User user = getUserByEmail(email);

        boolean isFirst = addressRepository.countByUser_Id(user.getId()) == 0;
        boolean shouldBeDefault = isFirst || Boolean.TRUE.equals(request.getIsDefault());

        if (shouldBeDefault) {
            addressRepository.clearDefaultAddress(user.getId());
        }

        String prov = request.getProvince() != null ? request.getProvince().trim() : "";
        String dist = request.getDistrict() != null ? request.getDistrict().trim() : "";
        String war = request.getWard() != null ? request.getWard().trim() : "";

        UserAddress address = UserAddress.builder()
                .user(user)
                .receiverName(request.getReceiverName().trim())
                .addressType(request.getAddressType() != null && !request.getAddressType().isBlank() ? request.getAddressType().trim() : "Nhà riêng")
                .receiverPhone(request.getReceiverPhone().trim())
                .province(prov)
                .district(dist)
                .ward(war)
                .addressLine(request.getAddressLine().trim())
                .isDefault(shouldBeDefault)
                .build();

        address = addressRepository.save(address);
        return mapToUserAddressResponse(address);
    }

    /**
     * Cập nhật địa chỉ
     */
    @Transactional
    public UserAddressResponse updateAddress(String email, Long addressId, UserAddressRequest request) {
        User user = getUserByEmail(email);
        UserAddress address = addressRepository.findByIdAndUser_Id(addressId, user.getId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy địa chỉ"));

        if (Boolean.TRUE.equals(request.getIsDefault()) && !Boolean.TRUE.equals(address.getIsDefault())) {
            addressRepository.clearDefaultAddress(user.getId());
            address.setIsDefault(true);
        }

        address.setReceiverName(request.getReceiverName().trim());
        if (request.getAddressType() != null) {
            address.setAddressType(request.getAddressType().trim());
        }
        address.setReceiverPhone(request.getReceiverPhone().trim());
        if (request.getProvince() != null) address.setProvince(request.getProvince().trim());
        if (request.getDistrict() != null) address.setDistrict(request.getDistrict().trim());
        if (request.getWard() != null) address.setWard(request.getWard().trim());
        address.setAddressLine(request.getAddressLine().trim());

        address = addressRepository.save(address);
        return mapToUserAddressResponse(address);
    }

    /**
     * Xóa địa chỉ
     */
    @Transactional
    public void deleteAddress(String email, Long addressId) {
        User user = getUserByEmail(email);
        UserAddress address = addressRepository.findByIdAndUser_Id(addressId, user.getId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy địa chỉ"));

        boolean wasDefault = Boolean.TRUE.equals(address.getIsDefault());
        addressRepository.delete(address);
        addressRepository.flush();

        if (wasDefault) {
            List<UserAddress> remaining = addressRepository.findAllByUser_IdAndIdNotOrderByCreatedAtAsc(user.getId(), addressId);
            if (!remaining.isEmpty()) {
                UserAddress newDefault = remaining.get(0);
                newDefault.setIsDefault(true);
                addressRepository.save(newDefault);
            }
        }
    }

    /**
     * Đặt địa chỉ làm mặc định
     */
    @Transactional
    public UserAddressResponse setDefaultAddress(String email, Long addressId) {
        User user = getUserByEmail(email);
        UserAddress address = addressRepository.findByIdAndUser_Id(addressId, user.getId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy địa chỉ"));

        addressRepository.clearDefaultAddress(user.getId());
        address.setIsDefault(true);
        address = addressRepository.save(address);
        return mapToUserAddressResponse(address);
    }

    /**
     * Lấy danh sách đơn hàng của người dùng
     */
    @Transactional(readOnly = true)
    public List<UserOrderResponse> getMyOrders(String email) {
        User user = getUserByEmail(email);
        return orderRepository.findByUser_IdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(this::mapToOrderResponse)
                .toList();
    }

    /**
     * Lấy chi tiết đơn hàng
     */
    @Transactional(readOnly = true)
    public UserOrderResponse getOrderDetails(String email, String orderCode) {
        User user = getUserByEmail(email);
        return orderRepository.findByOrderCodeAndUser_Id(orderCode, user.getId())
                .map(this::mapToOrderResponse)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy đơn hàng với mã " + orderCode));
    }

    // --- Helper Methods ---
    private User getUserByEmail(String email) {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy thông tin người dùng."));
    }

    private String formatFullAddress(UserAddress addr) {
        StringBuilder sb = new StringBuilder();
        if (addr.getAddressLine() != null && !addr.getAddressLine().isBlank()) {
            sb.append(addr.getAddressLine().trim());
        }
        if (addr.getWard() != null && !addr.getWard().isBlank()) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(addr.getWard().trim());
        }
        if (addr.getDistrict() != null && !addr.getDistrict().isBlank()) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(addr.getDistrict().trim());
        }
        if (addr.getProvince() != null && !addr.getProvince().isBlank()) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(addr.getProvince().trim());
        }
        return sb.toString();
    }

    private UserProfileResponse.DefaultAddressSummary mapToDefaultAddress(UserAddress addr) {
        String fullAddress = formatFullAddress(addr);

        return UserProfileResponse.DefaultAddressSummary.builder()
                .id(addr.getId())
                .receiverName(addr.getReceiverName())
                .addressType(addr.getAddressType())
                .receiverPhone(addr.getReceiverPhone())
                .fullAddress(fullAddress)
                .build();
    }

    private UserAddressResponse mapToUserAddressResponse(UserAddress addr) {
        String fullAddress = formatFullAddress(addr);

        return UserAddressResponse.builder()
                .id(addr.getId())
                .receiverName(addr.getReceiverName())
                .addressType(addr.getAddressType())
                .receiverPhone(addr.getReceiverPhone())
                .province(addr.getProvince())
                .district(addr.getDistrict())
                .ward(addr.getWard())
                .addressLine(addr.getAddressLine())
                .fullAddress(fullAddress)
                .isDefault(addr.getIsDefault())
                .build();
    }

    private UserOrderResponse mapToOrderResponse(Order order) {
        List<OrderItem> items = orderItemRepository.findByOrder_Id(order.getId());
        List<UserOrderResponse.OrderItemSummary> itemSummaries = items.stream()
                .map(item -> UserOrderResponse.OrderItemSummary.builder()
                        .id(item.getId())
                        .productId(item.getProduct() != null ? item.getProduct().getId() : null)
                        .productName(item.getProductName())
                        .productSku(item.getProductSku())
                        .productImageUrl(item.getProductImageUrl())
                        .selectedOptions(item.getSelectedOptions())
                        .unitPrice(item.getUnitPrice())
                        .quantity(item.getQuantity())
                        .lineTotal(item.getLineTotal())
                        .build())
                .toList();

        int totalQuantity = items.stream().mapToInt(OrderItem::getQuantity).sum();
        String fullAddress = String.format("%s, %s, %s, %s",
                order.getAddressLine(), order.getWard(), order.getDistrict(), order.getProvince());

        String statusLabel = switch (order.getStatus()) {
            case "PENDING" -> "Đã tiếp nhận · Chờ xác nhận";
            case "CONFIRMED" -> "Đã xác nhận";
            case "SHIPPING" -> "Đang giao hàng";
            case "DELIVERED" -> "Đã giao hàng";
            case "CANCELLED" -> "Đã hủy";
            default -> order.getStatus();
        };

        return UserOrderResponse.builder()
                .id(order.getId())
                .orderCode(order.getOrderCode())
                .createdAt(order.getCreatedAt())
                .status(order.getStatus())
                .statusLabel(statusLabel)
                .paymentMethod(order.getPaymentMethod())
                .paymentStatus(order.getPaymentStatus())
                .subtotalAmount(order.getSubtotalAmount())
                .discountAmount(order.getDiscountAmount())
                .shippingFee(order.getShippingFee())
                .totalAmount(order.getTotalAmount())
                .customerName(order.getCustomerName())
                .customerPhone(order.getCustomerPhone())
                .deliveryAddress(fullAddress)
                .totalQuantity(totalQuantity)
                .items(itemSummaries)
                .build();
    }
}
