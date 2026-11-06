package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import threads.tech.entity.UserAddress;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserAddressRepository
        extends JpaRepository<UserAddress, Long> {

    // Lấy địa chỉ theo User
    List<UserAddress> findAllByUser_IdOrderByCreatedAtAsc(Long userId);

    // Tìm địa chỉ thuộc User
    Optional<UserAddress> findByIdAndUser_Id(
            Long id,
            Long userId
    );

    // Đếm số địa chỉ của User
    long countByUser_Id(Long userId);
}