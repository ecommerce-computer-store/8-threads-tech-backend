package threads.tech.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.request.user.UpdateProfileRequest;
import threads.tech.dto.request.user.UserAddressRequest;
import threads.tech.dto.response.location.ResolvedLocation;
import threads.tech.dto.response.user.UserAddressResponse;
import threads.tech.dto.response.UserProfileResponse;
import threads.tech.dto.response.user.UserOrderResponse;
import threads.tech.entity.Order;
import threads.tech.entity.OrderItem;
import threads.tech.entity.User;
import threads.tech.entity.UserAddress;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.mapper.OrderMapper;
import threads.tech.service.order.OrderReceiptPolicy;
import threads.tech.mapper.UserAddressMapper;
import threads.tech.mapper.UserMapper;
import threads.tech.repository.OrderItemRepository;
import threads.tech.repository.OrderRepository;
import threads.tech.repository.UserAddressRepository;
import threads.tech.repository.UserRepository;
import threads.tech.service.audit.AuditService;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserProfileService {

    private final UserRepository userRepository;
    private final UserAddressRepository addressRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;

    private final LocationService locationService;
    private final AuditService auditService;

    private final UserMapper userMapper;
    private final UserAddressMapper addressMapper;
    private final OrderMapper orderMapper;

    /**
     * Lấy thông tin hiển thị cho trang Hồ sơ cá nhân
     */
    @Transactional(readOnly = true)
    public UserProfileResponse getMyProfile(String email) {
        User user = getUserByEmail(email);

        UserProfileResponse response = userMapper.toProfileResponse(user);
        // Địa chỉ mặc định hiển thị ở block bên dưới
        response.setDefaultAddress(
                addressRepository.findByUser_IdAndIsDefaultTrue(user.getId())
                        .map(addressMapper::toDefaultAddressSummary)
                        .orElse(null)
        );

        // Đơn hàng mới nhất
        response.setLatestOrder(
                orderRepository.findFirstByUser_IdOrderByCreatedAtDesc(user.getId())
                        .map(this::toOrderResponse)
                        .orElse(null)
        );

        return response;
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

        userMapper.updateProfile(request, user);

        userRepository.save(user);
        auditService.log(user, "PROFILE", "UPDATE_PROFILE", "SUCCESS", false, "Cập nhật thông tin cá nhân");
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
                .map(addressMapper::toResponse)
                .toList();
    }

    /**
     * Thêm địa chỉ mới
     */
    @Transactional
    public UserAddressResponse createAddress(String email, UserAddressRequest request) {
        User user = getUserByEmail(email);

        long existingCount = addressRepository.countByUser_Id(user.getId());
        if (existingCount >= 2) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Mỗi tài khoản chỉ được lưu tối đa 2 địa chỉ"
            );
        }

        boolean isFirst = existingCount == 0;
        boolean shouldBeDefault = isFirst || Boolean.TRUE.equals(request.getIsDefault());

        if (shouldBeDefault) {
            addressRepository.clearDefaultAddress(user.getId());
        }

        UserAddress address = addressMapper.toEntity(request);
        applyLocation(address, request);
        address.setUser(user);
        address.setIsDefault(shouldBeDefault);

        address = addressRepository.save(address);
        return addressMapper.toResponse(address);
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

        addressMapper.updateEntity(request, address);
        applyLocation(address, request);

        address = addressRepository.save(address);
        return addressMapper.toResponse(address);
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
        return addressMapper.toResponse(address);
    }

    /**
     * Lấy danh sách đơn hàng của người dùng
     */
    @Transactional(readOnly = true)
    public List<UserOrderResponse> getMyOrders(String email) {
        User user = getUserByEmail(email);
        return orderRepository.findByUser_IdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(this::toOrderResponse)
                .toList();
    }

    /**
     * Lấy chi tiết đơn hàng
     */
    @Transactional(readOnly = true)
    public UserOrderResponse getOrderDetails(String email, String orderCode) {
        User user = getUserByEmail(email);
        return orderRepository.findByOrderCodeAndUser_Id(orderCode, user.getId())
                .map(this::toOrderResponse)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy đơn hàng với mã " + orderCode));
    }

    // --- Helper Methods ---
    private User getUserByEmail(String email) {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy thông tin người dùng."));
    }

    private UserOrderResponse toOrderResponse(Order order) {
        List<OrderItem> items = orderItemRepository.findByOrder_Id(order.getId());
        UserOrderResponse response = orderMapper.toResponse(order, items);

        // Khách tự hủy khi shop chưa xác nhận; "Đã nhận hàng" sau khi shop giao
        response.setCanCancel("PENDING".equals(order.getStatus()));
        response.setStatusLabel(OrderReceiptPolicy.statusLabel(order));
        response.setReceived(OrderReceiptPolicy.isReceived(order));
        response.setCanConfirmReceived(OrderReceiptPolicy.canConfirmReceived(order));
        response.setAutoReceiveAt(OrderReceiptPolicy.autoReceiveAt(order));
        return response;
    }

    /** Tra mã tỉnh/xã, kiểm tra xã thuộc tỉnh, rồi lưu cả mã lẫn tên. Địa giới mới không có quận/huyện. */
    private void applyLocation(UserAddress address, UserAddressRequest request) {
        ResolvedLocation loc = locationService.resolve(request.getProvinceCode(), request.getWardCode());
        address.setProvinceCode(loc.provinceCode());
        address.setProvince(loc.provinceName());
        address.setWardCode(loc.wardCode());
        address.setWard(loc.wardName());
        address.setDistrict(null);
    }
}
