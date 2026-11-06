package threads.tech.mapper;

import org.mapstruct.Mapper;
import threads.tech.dto.response.UserProfileResponse;
import threads.tech.entity.User;

@Mapper(componentModel = "spring")
public interface UserMapper {

    UserProfileResponse toProfileResponse(User user);
}