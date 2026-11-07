package threads.tech.dto.response.category;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class CategoryResponse {

    private Long id;

    private Long parentId;

    private String parentName;

    private String name;

    private String slug;

    private String description;

    private String status;
}

