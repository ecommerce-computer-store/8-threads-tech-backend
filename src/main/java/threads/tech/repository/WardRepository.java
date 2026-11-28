package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import threads.tech.entity.Ward;

import java.util.List;
import java.util.Optional;

public interface WardRepository extends JpaRepository<Ward, String> {

    List<Ward> findByProvinceCodeOrderByNameAsc(String provinceCode);

    /** Xã phải thuộc đúng tỉnh: chặn trường hợp FE gửi cặp mã không khớp. */
    Optional<Ward> findByCodeAndProvinceCode(String code, String provinceCode);
}