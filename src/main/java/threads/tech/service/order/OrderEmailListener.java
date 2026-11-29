package threads.tech.service.order;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.HtmlUtils;
import threads.tech.entity.Order;
import threads.tech.entity.OrderItem;
import threads.tech.repository.OrderItemRepository;
import threads.tech.repository.OrderRepository;
import threads.tech.service.EmailService;
import threads.tech.service.admin.AdminNotificationService;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

/**
 * Gửi email xác nhận đơn hàng (UC44, UC45, UC46).
 *
 * AFTER_COMMIT: chỉ gửi khi đơn/ thanh toán đã lưu chắc chắn; transaction rollback thì không gửi.
 * @Async: chạy ở luồng khác, SMTP chậm hay lỗi cũng không làm chậm/hỏng việc đặt hàng.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEmailListener {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final EmailService emailService;
    private final AdminNotificationService adminNotificationService;

    @Value("${app.frontend-url:http://localhost:5173}")
    private String frontendUrl;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderEmail(OrderEmailEvent event) {
        try {
            Order order = orderRepository.findById(event.orderId()).orElse(null);

            if (order == null || order.getCustomerEmail() == null) {
                return;
            }

            List<OrderItem> items = orderItemRepository.findByOrder_Id(order.getId());

            boolean paid = event.type() == OrderEmailEvent.Type.PAID;

            String subject = (paid ? "Thanh toán thành công - Đơn " : "Đặt hàng thành công - Đơn ")
                    + order.getOrderCode();

            emailService.sendHtml(order.getCustomerEmail(), subject, buildHtml(order, items, paid));

            log.info("Đã gửi email {} cho đơn {}", event.type(), order.getOrderCode());
            adminNotificationService.notifyNewOrder(order, items, paid);
            adminNotificationService.notifyLowStockIfNeeded(items);
        } catch (RuntimeException e) {
            // Gửi email thất bại không được ảnh hưởng đơn hàng: chỉ ghi log
            log.error("Không gửi được email {} cho đơn id={}", event.type(), event.orderId(), e);
        }
    }

    private String buildHtml(Order order, List<OrderItem> items, boolean paid) {
        StringBuilder rows = new StringBuilder();

        for (OrderItem item : items) {
            rows.append("<tr>")
                    .append(td(esc(item.getProductName()), "left"))
                    .append(td("× " + item.getQuantity(), "left"))
                    .append(td(money(item.getLineTotal()), "right"))
                    .append("</tr>");
        }

        String headline = paid
                ? "Chúng tôi đã nhận được thanh toán qua " + esc(order.getPaymentMethod())
                + ". Đơn hàng đang chờ 8Threads xác nhận."
                : "Đơn hàng của bạn đã được tiếp nhận. Bạn thanh toán khi nhận hàng (COD).";

        String address = java.util.stream.Stream.of(
                        order.getAddressLine(), order.getWard(), order.getDistrict(), order.getProvince())
                .filter(s -> s != null && !s.isBlank())
                .map(OrderEmailListener::esc)
                .collect(java.util.stream.Collectors.joining(", "));

        return """
                <div style="font-family:Arial,sans-serif;max-width:560px;margin:auto;color:#222">
                  <h2 style="margin-bottom:4px">%s</h2>
                  <p style="margin-top:0;color:#555">Mã đơn hàng: <b>%s</b></p>
                  <p>Xin chào %s,</p>
                  <p>%s</p>
                  <table width="100%%" cellpadding="6" style="border-collapse:collapse;border-top:1px solid #ddd">
                    %s
                    <tr><td colspan="2">Phí vận chuyển</td><td align="right">%s</td></tr>
                    <tr><td colspan="2"><b>Tổng cộng</b></td><td align="right"><b>%s</b></td></tr>
                  </table>
                  <p><b>Giao đến:</b> %s<br><b>Điện thoại:</b> %s</p>
                  <p><a href="%s/don-hang">Xem đơn hàng của tôi</a></p>
                  <p style="color:#888;font-size:12px">Email tự động từ 8ThreadsTech, vui lòng không trả lời.</p>
                </div>
                """.formatted(
                paid ? "Thanh toán thành công" : "Đặt hàng thành công",
                esc(order.getOrderCode()),
                esc(order.getCustomerName()),
                headline,
                rows,
                money(order.getShippingFee()),
                money(order.getTotalAmount()),
                address,
                esc(order.getCustomerPhone()),
                frontendUrl
        );
    }

    private static String td(String content, String align) {
        return "<td align=\"" + align + "\" style=\"border-bottom:1px solid #eee\">" + content + "</td>";
    }

    /** Escape dữ liệu khách nhập (tên, địa chỉ...) để không chèn được HTML vào email */
    private static String esc(String value) {
        return value == null ? "" : HtmlUtils.htmlEscape(value);
    }

    private static String money(BigDecimal value) {
        NumberFormat format = NumberFormat.getInstance(Locale.of("vi", "VN"));
        return format.format(value == null ? BigDecimal.ZERO : value) + " ₫";
    }
}