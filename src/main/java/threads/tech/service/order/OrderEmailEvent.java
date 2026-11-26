package threads.tech.service.order;

/**
 * "Có một email đơn hàng cần gửi". Chỉ mang id: listener tự đọc dữ liệu mới nhất sau khi commit.
 */
public record OrderEmailEvent(Long orderId, Type type) {

    public enum Type {
        PLACED, // đặt hàng COD thành công
        PAID    // thanh toán online thành công
    }

    public static OrderEmailEvent placed(Long orderId) {
        return new OrderEmailEvent(orderId, Type.PLACED);
    }

    public static OrderEmailEvent paid(Long orderId) {
        return new OrderEmailEvent(orderId, Type.PAID);
    }
}