package threads.tech.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.response.order.ShippingMethodResponse;
import threads.tech.repository.ShippingMethodRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ShippingMethodService {

    private final ShippingMethodRepository shippingMethodRepository;

    @Transactional(readOnly = true)
    public List<ShippingMethodResponse> getActiveMethods() {
        return shippingMethodRepository
                .findByStatusOrderByBaseCostAscIdAsc("ACTIVE")
                .stream()
                .map(method -> ShippingMethodResponse.builder()
                        .code(method.getCode())
                        .name(method.getName())
                        .description(method.getDescription())
                        .baseCost(method.getBaseCost())
                        .build())
                .toList();
    }
}
