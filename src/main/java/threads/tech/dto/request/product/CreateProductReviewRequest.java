package threads.tech.dto.request.product;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class CreateProductReviewRequest {

    @NotNull(message = "orderItemId không được để trống")
    private Long orderItemId;

    @NotNull(message = "rating không được để trống")
    @Min(value = 1, message = "rating tối thiểu là 1")
    @Max(value = 5, message = "rating tối đa là 5")
    private Integer rating;

    @Size(max = 2000, message = "comment không được vượt quá 2000 ký tự")
    private String comment;

    private List<@Size(max = 50, message = "Mỗi thẻ không được vượt quá 50 ký tự") String> tags;
}
