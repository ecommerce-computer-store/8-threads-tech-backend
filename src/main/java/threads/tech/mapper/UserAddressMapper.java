package threads.tech.mapper;

import org.mapstruct.*;
import threads.tech.dto.request.user.UserAddressRequest;
import threads.tech.dto.response.UserProfileResponse;
import threads.tech.dto.response.user.UserAddressResponse;
import threads.tech.entity.UserAddress;

import java.util.stream.Collectors;
import java.util.stream.Stream;

@Mapper(
        componentModel = "spring",
        builder = @Builder(disableBuilder = true)
)
public interface UserAddressMapper {

    // Entity -> Response DTO
    @Mapping(target = "fullAddress", expression = "java(formatFullAddress(address))")
    UserAddressResponse toResponse(UserAddress address);

    // Entity -> địa chỉ mặc định hiển thị ở trang Hồ sơ
    @Mapping(target = "fullAddress", expression = "java(formatFullAddress(address))")
    UserProfileResponse.DefaultAddressSummary toDefaultAddressSummary(UserAddress address);

    // Request DTO -> Entity
    // user, isDefault và các field tỉnh/xã do service set (tỉnh/xã phải tra mã trong DB)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "user", ignore = true)
    @Mapping(target = "isDefault", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "province", ignore = true)
    @Mapping(target = "provinceCode", ignore = true)
    @Mapping(target = "ward", ignore = true)
    @Mapping(target = "wardCode", ignore = true)
    @Mapping(target = "district", ignore = true)
    @Mapping(target = "receiverName", qualifiedByName = "trim")
    @Mapping(target = "receiverPhone", qualifiedByName = "trim")
    @Mapping(target = "addressLine", qualifiedByName = "trim")
    @Mapping(target = "addressType", qualifiedByName = "addressTypeOrDefault")
    UserAddress toEntity(UserAddressRequest request);

    // Cập nhật Entity từ Request DTO (field null giữ nguyên). Tỉnh/xã do service xử lý.
    @BeanMapping(
            ignoreByDefault = true,
            nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE
    )
    @Mapping(target = "receiverName", source = "receiverName", qualifiedByName = "trim")
    @Mapping(target = "receiverPhone", source = "receiverPhone", qualifiedByName = "trim")
    @Mapping(target = "addressLine", source = "addressLine", qualifiedByName = "trim")
    @Mapping(target = "addressType", source = "addressType", qualifiedByName = "trim")
    void updateEntity(UserAddressRequest request, @MappingTarget UserAddress address);

    // ===== Helper =====

    /** "12 Nguyễn Huệ, Phường Sài Gòn, Thành phố Hồ Chí Minh" (bỏ qua phần trống, gồm cả quận/huyện của địa chỉ cũ) */
    default String formatFullAddress(UserAddress address) {
        return Stream.of(
                        address.getAddressLine(),
                        address.getWard(),
                        address.getDistrict(),
                        address.getProvince()
                )
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .collect(Collectors.joining(", "));
    }

    @Named("trim")
    default String trim(String value) {
        return value == null ? null : value.trim();
    }

    @Named("addressTypeOrDefault")
    default String addressTypeOrDefault(String addressType) {
        return addressType == null || addressType.isBlank() ? "Nhà riêng" : addressType.trim();
    }
}