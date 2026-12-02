package threads.tech.controller.admin;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import threads.tech.dto.request.aftersales.*;
import threads.tech.dto.response.aftersales.AdminAfterSalesRequestResponse;
import threads.tech.dto.response.aftersales.AdminExchangePricePreviewResponse;
import threads.tech.service.aftersales.AdminAfterSalesService;

import java.util.List;

@RestController
@RequestMapping("/api/admin/after-sales/exchanges")
@RequiredArgsConstructor
public class AdminAfterSalesExchangeController {

    private final AdminAfterSalesService adminAfterSalesService;

    @GetMapping
    public List<AdminAfterSalesRequestResponse> getExchangeRequests(
            @RequestParam(required = false) String status
    ) {
        return adminAfterSalesService.getExchangeRequests(status);
    }

    @GetMapping("/{id}")
    public AdminAfterSalesRequestResponse getExchangeDetail(
            @PathVariable Long id
    ) {
        return adminAfterSalesService.getExchangeDetail(id);
    }

    @PutMapping("/{id}/approve")
    public AdminAfterSalesRequestResponse approveExchange(
            @PathVariable Long id,
            @RequestParam(required = false) String adminNote,
            Authentication authentication
    ) {
        return adminAfterSalesService.approveExchange(
                id,
                authentication.getName(),
                adminNote
        );
    }

    @PutMapping("/{id}/reject")
    public AdminAfterSalesRequestResponse rejectExchange(
            @PathVariable Long id,
            @RequestParam String rejectReason,
            Authentication authentication
    ) {
        return adminAfterSalesService.rejectExchange(
                id,
                authentication.getName(),
                rejectReason
        );
    }

    @PutMapping("/{id}/receive")
    public AdminAfterSalesRequestResponse receiveExchange(
            @PathVariable Long id,
            @RequestBody AdminReceiveReturnRequest request,
            Authentication authentication
    ) {
        return adminAfterSalesService.receiveExchange(
                id,
                authentication.getName(),
                request
        );
    }

    @PutMapping("/{id}/inspect")
    public AdminAfterSalesRequestResponse inspectExchange(
            @PathVariable Long id,
            @RequestBody(required = false) AdminInspectReturnRequest request,
            Authentication authentication
    ) {
        return adminAfterSalesService.inspectExchange(
                id,
                authentication.getName(),
                request
        );
    }

    @PutMapping("/{id}/complete-inspection")
    public AdminAfterSalesRequestResponse completeExchangeInspection(
            @PathVariable Long id,
            @Valid @RequestBody AdminCompleteReturnInspectionRequest request,
            Authentication authentication
    ) {
        return adminAfterSalesService.completeExchangeInspection(
                id,
                authentication.getName(),
                request
        );
    }

    @PutMapping("/{id}/confirm-payment")
    public AdminAfterSalesRequestResponse confirmExchangePayment(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return adminAfterSalesService.confirmExchangePayment(
                id,
                authentication.getName()
        );
    }

    @PutMapping("/{id}/complete")
    public AdminAfterSalesRequestResponse completeExchange(
            @PathVariable Long id,
            @Valid @RequestBody AdminCompleteExchangeRequest request,
            Authentication authentication
    ) {
        return adminAfterSalesService.completeExchange(
                id,
                authentication.getName(),
                request
        );
    }

    @GetMapping("/{id}/preview")
    public AdminExchangePricePreviewResponse previewExchangePrice(
            @PathVariable Long id,
            @RequestParam Integer acceptedQuantity,
            @RequestParam Long targetVariantId
    ) {
        return adminAfterSalesService.previewExchangePrice(
                id,
                acceptedQuantity,
                targetVariantId
        );
    }
}