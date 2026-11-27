package threads.tech.dto.response.admin;

public record AdminCustomerStatsResponse(
        long totalCustomers,
        long newCustomers,
        long returningCustomers,
        long vipCustomers,
        long lockedCustomers
) {
}
