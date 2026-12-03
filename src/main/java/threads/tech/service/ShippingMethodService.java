package threads.tech.service;

import threads.tech.mapper.ShippingMethodMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.response.order.ShippingMethodResponse;
import threads.tech.repository.ShippingMethodRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ShippingMethodService {

    private final ShippingMethodMapper shippingMethodMapper;
    private final ShippingMethodRepository shippingMethodRepository;

    @Transactional(readOnly = true)
    public List<ShippingMethodResponse> getActiveMethods() {
        return shippingMethodMapper.toResponseList(
                shippingMethodRepository.findByStatusOrderByBaseCostAscIdAsc("ACTIVE")
        );
    }
}
