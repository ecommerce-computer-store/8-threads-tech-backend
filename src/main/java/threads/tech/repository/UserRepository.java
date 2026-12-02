package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import threads.tech.entity.User;

import java.time.LocalDateTime;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmailIgnoreCase(String email);

    // Sếp bấm nút trên Telegram -> tìm tài khoản theo Telegram user id
    Optional<User> findByTelegramUserId(Long telegramUserId);

    boolean existsByEmailIgnoreCase(String email);

    // Kiểm tra trùng số điện thoại khi cập nhật thông tin cá nhân (loại trừ chính user đó)
    boolean existsByPhoneAndIdNot(String phone, Long id);

    @Query("""
        select count(u) from User u
        where exists (select r from u.roles r where r.id = 1 or upper(r.code) = 'CUSTOMER')
          and not exists (select r from u.roles r where r.id = 2 or upper(r.code) = 'ADMIN')
        """)
    long countCustomers();

    @Query("""
        select count(u) from User u
        where u.status = :status
          and exists (select r from u.roles r where r.id = 1 or upper(r.code) = 'CUSTOMER')
          and not exists (select r from u.roles r where r.id = 2 or upper(r.code) = 'ADMIN')
        """)
    long countCustomersByStatus(@Param("status") String status);

    @Query("""
        select count(u) from User u
        where u.createdAt >= :since
          and exists (select r from u.roles r where r.id = 1 or upper(r.code) = 'CUSTOMER')
          and not exists (select r from u.roles r where r.id = 2 or upper(r.code) = 'ADMIN')
        """)
    long countNewCustomersSince(@Param("since") LocalDateTime since);
}