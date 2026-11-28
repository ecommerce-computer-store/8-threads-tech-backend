package threads.tech.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import threads.tech.common.api.ApiResponse;
import threads.tech.dto.response.location.LocationOption;
import threads.tech.service.LocationService;

import java.util.List;

/** Công khai (permitAll): danh sách tỉnh và xã cho các ô chọn địa chỉ. */
@RestController
@RequestMapping("/api/locations")
@RequiredArgsConstructor
public class LocationController {

    private final LocationService locationService;

    @GetMapping("/provinces")
    public ApiResponse<List<LocationOption>> provinces() {
        return ApiResponse.success("Danh sách tỉnh/thành phố", locationService.getProvinces());
    }

    @GetMapping("/provinces/{provinceCode}/wards")
    public ApiResponse<List<LocationOption>> wards(@PathVariable String provinceCode) {
        return ApiResponse.success("Danh sách phường/xã", locationService.getWards(provinceCode));
    }
}