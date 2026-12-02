package threads.tech.controller.aftersales;

import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import threads.tech.common.api.ApiResponse;
import threads.tech.dto.request.aftersales.CreateExchangeRequest;
import threads.tech.dto.response.aftersales.AfterSalesRequestResponse;
import threads.tech.service.aftersales.AfterSalesService;

@RestController
@RequestMapping("/api/after-sales/exchanges")
@RequiredArgsConstructor
public class AfterSalesExchangeController {

    private final AfterSalesService afterSalesService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<AfterSalesRequestResponse> createExchangeRequest(
            Authentication authentication,
            @ModelAttribute CreateExchangeRequest request
    ) {
        AfterSalesRequestResponse response =
                afterSalesService.createExchangeRequest(
                        authentication.getName(),
                        request
                );

        return ApiResponse.success(
                "Tạo yêu cầu EXCHANGE thành công",
                response
        );
    }
}