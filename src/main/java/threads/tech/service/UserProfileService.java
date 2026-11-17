package threads.tech.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.request.user.UpdateProfileRequest;
import threads.tech.dto.response.UserProfileResponse;
import threads.tech.entity.User;
import threads.tech.entity.UserAddress;
import threads.tech.repository.UserAddressRepository;
import threads.tech.repository.UserRepository;

@Service
@RequiredArgsConstructor
public class UserProfileService {

    private final UserRepository userRepository;
    private final UserAddressRepository addressRepository;

    /**
     * Lấy thông tin hiển thị cho trang Hồ sơ cá nhân
     */
    @Transactional(readOnly = true)
    public UserProfileResponse getMyProfile(String email) {
        User user = getUserByEmail(email);

        // Lấy địa chỉ mặc định hiển thị ở block bên dưới[cite: 1]
        UserProfileResponse.DefaultAddressSummary defaultAddress = addressRepository
                .findByUser_IdAndIsDefaultTrue(user.getId())
                .map(this::mapToDefaultAddress)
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
                .latestOrder(null) // Gắn sau khi hoàn thiện module Order
                .build();
    }

    /**
     * Cập nhật thông tin khi bấm nút "LƯU THAY ĐỔI"[cite: 1]
     */
    @Transactional
    public UserProfileResponse updateProfile(String email, UpdateProfileRequest request) {
        User user = getUserByEmail(email);

        if (userRepository.existsByPhoneAndIdNot(request.getPhone(), user.getId())) {
            throw new IllegalArgumentException("Số điện thoại này đã được sử dụng bởi tài khoản khác.");
        }

        user.setFullName(request.getFullName().trim());
        user.setPhone(request.getPhone().trim());
        user.setDateOfBirth(request.getDateOfBirth());
        user.setGender(request.getGender());
        user.setReceiveNewsletter(Boolean.TRUE.equals(request.getReceiveNewsletter()));

        userRepository.save(user);
        return getMyProfile(email);
    }

    // --- Helper Methods ---
    private User getUserByEmail(String email) {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy thông tin người dùng."));
    }

    private UserProfileResponse.DefaultAddressSummary mapToDefaultAddress(UserAddress addr) {
        String fullAddress = String.format("%s, %s, %s, %s",
                addr.getAddressLine(), addr.getWard(), addr.getDistrict(), addr.getProvince());

        return UserProfileResponse.DefaultAddressSummary.builder()
                .id(addr.getId())
                .receiverName(addr.getReceiverName())
                .receiverPhone(addr.getReceiverPhone())
                .fullAddress(fullAddress)
                .build();
    }
}