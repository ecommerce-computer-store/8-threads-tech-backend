package threads.tech.dto.response.location;

/** Mã + tên tỉnh/xã đã được BE kiểm tra, dùng để lưu vào địa chỉ và đơn hàng. */
public record ResolvedLocation(String provinceCode, String provinceName, String wardCode, String wardName) {}