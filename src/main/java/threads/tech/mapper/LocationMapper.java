package threads.tech.mapper;

import org.mapstruct.Mapper;
import threads.tech.dto.response.location.LocationOption;
import threads.tech.entity.Province;
import threads.tech.entity.Ward;

import java.util.List;

@Mapper(componentModel = "spring")
public interface LocationMapper {

    LocationOption toOption(Province province);

    LocationOption toOption(Ward ward);

    List<LocationOption> toProvinceOptions(List<Province> provinces);

    List<LocationOption> toWardOptions(List<Ward> wards);
}
