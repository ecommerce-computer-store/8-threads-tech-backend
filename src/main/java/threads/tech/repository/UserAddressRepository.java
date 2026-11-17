package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import threads.tech.entity.UserAddress;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserAddressRepository extends JpaRepository<UserAddress, Long> {

    // Lấy danh sách địa chỉ (đưa địa chỉ mặc định lên đầu, sau đó sắp xếp theo ngày tạo)
    List<UserAddress> findAllByUser_IdOrderByIsDefaultDescCreatedAtAsc(Long userId);

    // Lấy danh sách địa chỉ còn lại khi xóa một địa chỉ
    List<UserAddress> findAllByUser_IdAndIdNotOrderByCreatedAtAsc(Long userId, Long excludeId);

    // Tìm địa chỉ thuộc User (dùng khi Sửa hoặc Xóa)
    Optional<UserAddress> findByIdAndUser_Id(Long id, Long userId);

    // Lấy địa chỉ mặc định hiển thị ở trang Hồ sơ cá nhân
    Optional<UserAddress> findByUser_IdAndIsDefaultTrue(Long userId);

    // Bỏ trạng thái mặc định của tất cả địa chỉ thuộc User (trước khi set địa chỉ mới làm mặc định)
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE UserAddress a SET a.isDefault = false WHERE a.user.id = :userId")
    void clearDefaultAddress(@Param("userId") Long userId);

    // Đếm số địa chỉ của User (hiển thị "Địa chỉ đã lưu (2)")[cite: 2]
    long countByUser_Id(Long userId);
}