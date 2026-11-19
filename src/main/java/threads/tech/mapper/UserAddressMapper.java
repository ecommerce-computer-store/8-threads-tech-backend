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
    // user và isDefault do service set (cần user đăng nhập và logic địa chỉ mặc định)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "user", ignore = true)
    @Mapping(target = "isDefault", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "receiverName", qualifiedByName = "trim")
    @Mapping(target = "receiverPhone", qualifiedByName = "trim")
    @Mapping(target = "addressLine", qualifiedByName = "trim")
    @Mapping(target = "addressType", qualifiedByName = "addressTypeOrDefault")
    @Mapping(target = "province", qualifiedByName = "trimOrEmpty")
    @Mapping(target = "district", qualifiedByName = "trimOrEmpty")
    @Mapping(target = "ward", qualifiedByName = "trimOrEmpty")
    UserAddress toEntity(UserAddressRequest request);

    // Cập nhật Entity từ Request DTO
    // Field nào null trong request thì giữ nguyên giá trị cũ; isDefault do service xử lý riêng
    @BeanMapping(
            ignoreByDefault = true,
            nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE
    )
    @Mapping(target = "receiverName", source = "receiverName", qualifiedByName = "trim")
    @Mapping(target = "receiverPhone", source = "receiverPhone", qualifiedByName = "trim")
    @Mapping(target = "addressLine", source = "addressLine", qualifiedByName = "trim")
    @Mapping(target = "addressType", source = "addressType", qualifiedByName = "trim")
    @Mapping(target = "province", source = "province", qualifiedByName = "trim")
    @Mapping(target = "district", source = "district", qualifiedByName = "trim")
    @Mapping(target = "ward", source = "ward", qualifiedByName = "trim")
    void updateEntity(UserAddressRequest request, @MappingTarget UserAddress address);

    // ===== Helper =====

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

    @Named("trimOrEmpty")
    default String trimOrEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    @Named("addressTypeOrDefault")
    default String addressTypeOrDefault(String addressType) {
        return addressType == null || addressType.isBlank() ? "Nhà riêng" : addressType.trim();
    }
}
