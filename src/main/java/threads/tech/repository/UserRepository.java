package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import threads.tech.entity.User;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    // Kiểm tra trùng số điện thoại khi cập nhật thông tin cá nhân (loại trừ chính user đó)
    boolean existsByPhoneAndIdNot(String phone, Long id);
}