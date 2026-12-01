package threads.tech.controller.aftersales;

import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import threads.tech.common.api.ApiResponse;
import threads.tech.dto.request.aftersales.CreateReturnRequest;
import threads.tech.dto.response.aftersales.AfterSalesRequestResponse;
import threads.tech.service.aftersales.AfterSalesService;

@RestController
@RequestMapping("/api/after-sales/returns")
@RequiredArgsConstructor
public class AfterSalesController {

    private final AfterSalesService afterSalesService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<AfterSalesRequestResponse> createReturnRequest(
            Authentication authentication,
            @ModelAttribute CreateReturnRequest request
    ) {
        AfterSalesRequestResponse response =
                afterSalesService.createReturnRequest(
                        authentication.getName(),
                        request
                );

        return ApiResponse.success(
                "Tạo yêu cầu RETURN thành công",
                response
        );
    }
}