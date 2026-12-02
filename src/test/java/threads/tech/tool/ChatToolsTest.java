package threads.tech.tool;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import threads.tech.service.order.OrderService;
import threads.tech.service.product.ProductService;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatToolsTest {

    @Mock OrderService orderService;
    @Mock ProductService productService;

    @Test
    void productToolCallsServiceWithFiveResults() {
        ProductTools tools = new ProductTools(productService);
        when(productService.searchForChatbot("laptop", 5)).thenReturn(List.of());

        assertEquals(List.of(), tools.searchProducts("laptop"));
        verify(productService).searchForChatbot("laptop", 5);
    }

    @Test
    void orderByCodeReturnsNotFoundWhenThereIsNoMatchingOrder() {
        OrderTools tools = new OrderTools(orderService);
        when(orderService.findByCodeOfUser("ORD-1", 42L)).thenReturn(Optional.empty());

        assertEquals("NOT_FOUND",
                tools.orderByCode("ORD-1", new ToolContext(Map.of("userId", 42L))));
        verify(orderService).findByCodeOfUser("ORD-1", 42L);
    }

    @Test
    void toolsNeverAcceptUserIdAsModelArgument() {
        for (var method : OrderTools.class.getDeclaredMethods()) {
            if (method.isAnnotationPresent(Tool.class)) {
                assertFalse(List.of(method.getParameterTypes()).contains(Long.class));
                assertFalse(List.of(method.getParameters()).stream()
                        .anyMatch(parameter -> parameter.getName().equals("userId")));
            }
        }
    }
}
