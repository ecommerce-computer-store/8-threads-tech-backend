package threads.tech.mapper;

import org.mapstruct.Mapper;
import threads.tech.dto.response.UserAddressResponse;
import threads.tech.entity.UserAddress;

@Mapper(componentModel = "spring")
public interface AddressMapper {

    UserAddressResponse toResponse(UserAddress address);
}