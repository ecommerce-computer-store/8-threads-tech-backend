package threads.tech.mapper;

import org.mapstruct.*;
import threads.tech.dto.request.auth.RegisterRequest;
import threads.tech.dto.request.user.UpdateProfileRequest;
import threads.tech.dto.response.UserProfileResponse;
import threads.tech.entity.User;
import threads.tech.entity.Role;

import java.util.List;
import java.util.Locale;
import java.util.Set;

@Mapper(
        componentModel = "spring",
        builder = @Builder(disableBuilder = true)
)
public interface UserMapper {

    // Dùng cho AuthService: chỉ 6 field cơ bản (id, fullName, email, phone, status, createdAt)
    @Mapping(target = "dateOfBirth", ignore = true)
    @Mapping(target = "gender", ignore = true)
    @Mapping(target = "receiveNewsletter", ignore = true)
    @Mapping(target = "defaultAddress", ignore = true)
    @Mapping(target = "latestOrder", ignore = true)
    @Mapping(target = "roles", expression = "java(toRoleCodes(user.getRoles()))")
    UserProfileResponse toBasicResponse(User user);

    // Dùng cho UserProfileService: defaultAddress và latestOrder do service tự set
    @Mapping(target = "defaultAddress", ignore = true)
    @Mapping(target = "latestOrder", ignore = true)
    @Mapping(target = "roles", expression = "java(toRoleCodes(user.getRoles()))")
    UserProfileResponse toProfileResponse(User user);

    // Đăng ký: passwordHash và roles do AuthService xử lý (cần PasswordEncoder, RoleRepository)
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "fullName", source = "fullName")
    @Mapping(target = "email", source = "email", qualifiedByName = "normalizeEmail")
    @Mapping(target = "status", constant = "PENDING")
    User toEntity(RegisterRequest request);

    // Cập nhật hồ sơ cá nhân
    // - phone null thì giữ nguyên giá trị cũ
    // - dateOfBirth, gender null thì xóa giá trị cũ (giống code cũ)
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "fullName", source = "fullName", qualifiedByName = "trim")
    @Mapping(
            target = "phone",
            source = "phone",
            qualifiedByName = "trim",
            nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE
    )
    @Mapping(target = "dateOfBirth", source = "dateOfBirth")
    @Mapping(target = "gender", source = "gender")
    @Mapping(
            target = "receiveNewsletter",
            expression = "java(Boolean.TRUE.equals(request.getReceiveNewsletter()))"
    )
    void updateProfile(UpdateProfileRequest request, @MappingTarget User user);

    @Named("trim")
    default String trim(String value) {
        return value == null ? null : value.trim();
    }

    @Named("normalizeEmail")
    default String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase();
    }

    default List<String> toRoleCodes(Set<Role> roles) {
        if (roles == null) return List.of();
        return roles.stream()
                .map(Role::resolveRoleCode)
                .map(role -> role.toUpperCase(Locale.ROOT))
                .map(role -> role.startsWith("ROLE_") ? role.substring(5) : role)
                .sorted()
                .toList();
    }
}
