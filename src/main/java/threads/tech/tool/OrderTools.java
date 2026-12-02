package threads.tech.tool;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import threads.tech.service.order.OrderService;

import java.util.Optional;

@Component
public class OrderTools {

    private final OrderService orderService;

    public OrderTools(OrderService orderService) {
        this.orderService = orderService;
    }

    @Tool(description = "Tra cứu trạng thái đơn hàng theo mã của khách đang đăng nhập.")
    public Object orderByCode(
            @ToolParam(description = "Mã đơn hàng cần tra cứu") String orderCode,
            ToolContext toolContext
    ) {
        Long userId = getUserId(toolContext);
        if (userId == null) {
            return "LOGIN_REQUIRED";
        }
        Optional<OrderService.OrderStatusDto> order =
                orderService.findByCodeOfUser(orderCode, userId);
        if (order.isEmpty()) {
            return "NOT_FOUND";
        }
        return order.get();
    }

    private Long getUserId(ToolContext toolContext) {
        if (toolContext == null) {
            return null;
        }
        Object userId = toolContext.getContext().get("userId");
        return userId instanceof Long id ? id : null;
    }
}
