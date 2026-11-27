package threads.tech.dto.response.admin;

import java.math.BigDecimal;

/** Kết quả gom nhóm từ JPQL: sản phẩm bán chạy. */
public record TopProductRow(Long productId, String productName, String imageUrl,
                            Long soldQuantity, BigDecimal revenue) {}