package threads.tech.dto.request.category;

import lombok.Data;

@Data
public class CategoryRequest {

    private Long parentId;

    private String name;

    private String slug;

    private String description;

    private String status;
}

