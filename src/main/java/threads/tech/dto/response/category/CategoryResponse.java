package threads.tech.dto.response.category;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CategoryResponse {

    private Long id;

    private Long parentId;

    private String parentName;

    private String name;

    private String slug;

    private String description;

    private String status;
}

