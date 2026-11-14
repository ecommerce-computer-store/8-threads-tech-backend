package threads.tech.service.product;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class ProductCacheWarmer {

    private final ProductQueryService productQueryService;

    // Các trang FE hay gọi. Key phải trùng tham số FE gửi: page-size-sortBy-sortDirection
    private void refreshHotPages() {
        productQueryService.refresh(
                0, 9, "id", "asc",
                null, null, null, null,
                null, null, null, null
        );

        productQueryService.refresh(
                0, 9, "createdAt", "desc",
                null, null, null, null,
                null, null, null, null
        );
    }

    // Làm nóng khi app khởi động xong
    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        long start = System.currentTimeMillis();
        try {
            refreshHotPages();
            log.info("Warm-up cache sản phẩm xong sau {}ms", System.currentTimeMillis() - start);
        } catch (Exception e) {
            log.warn("Warm-up cache lỗi: {}", e.getMessage());
        }
    }

    // Làm mới nền mỗi 5 phút: ghi đè bằng @CachePut nên không có lúc cache trống
    @Scheduled(initialDelay = 300_000, fixedDelay = 300_000)
    public void scheduledRefresh() {
        try {
            refreshHotPages();
        } catch (Exception e) {
            log.warn("Làm mới cache lỗi: {}", e.getMessage());
        }
    }
}