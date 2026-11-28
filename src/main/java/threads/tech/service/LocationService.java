package threads.tech.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.response.location.LocationOption;
import threads.tech.dto.response.location.ResolvedLocation;
import threads.tech.entity.Province;
import threads.tech.entity.Ward;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.repository.ProvinceRepository;
import threads.tech.repository.WardRepository;

import java.util.List;

/**
 * Địa giới hành chính 2 cấp (tỉnh -> xã) sau sáp nhập.
 * FE chỉ gửi MÃ; tên luôn lấy từ DB để không bị sửa tay.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LocationService {

    private final ProvinceRepository provinceRepository;
    private final WardRepository wardRepository;

    public List<LocationOption> getProvinces() {
        return provinceRepository.findAllByOrderByNameAsc().stream()
                .map(p -> new LocationOption(p.getCode(), p.getName()))
                .toList();
    }

    public List<LocationOption> getWards(String provinceCode) {
        return wardRepository.findByProvinceCodeOrderByNameAsc(provinceCode).stream()
                .map(w -> new LocationOption(w.getCode(), w.getName()))
                .toList();
    }

    /** Kiểm tra cặp mã tỉnh/xã và trả về tên tương ứng. */
    public ResolvedLocation resolve(String provinceCode, String wardCode) {
        if (isBlank(provinceCode)) throw invalid("Vui lòng chọn tỉnh/thành phố");
        if (isBlank(wardCode)) throw invalid("Vui lòng chọn phường/xã");

        Province province = provinceRepository.findById(provinceCode.trim())
                .orElseThrow(() -> invalid("Tỉnh/thành phố không hợp lệ"));

        Ward ward = wardRepository.findByCodeAndProvinceCode(wardCode.trim(), province.getCode())
                .orElseThrow(() -> invalid("Phường/xã không thuộc tỉnh/thành phố đã chọn"));

        return new ResolvedLocation(province.getCode(), province.getName(), ward.getCode(), ward.getName());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.INVALID_REQUEST, message);
    }
}