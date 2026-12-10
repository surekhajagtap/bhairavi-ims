package in.bhairavi.app.payout.api;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;

import in.bhairavi.app.investor.InvestorFacade;
import in.bhairavi.app.investor.InvestorRef;
import in.bhairavi.app.payout.api.PayoutDtos.PaidRequest;
import in.bhairavi.app.payout.api.PayoutDtos.PayoutResponse;
import in.bhairavi.app.payout.application.PayoutService;
import in.bhairavi.app.payout.domain.Payout;
import in.bhairavi.app.shared.security.CurrentUser;
import in.bhairavi.app.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payouts")
@Tag(name = "Payouts")
class PayoutController {

    private final PayoutService payouts;
    private final InvestorFacade investors;

    PayoutController(PayoutService payouts, InvestorFacade investors) {
        this.payouts = payouts;
        this.investors = investors;
    }

    @Operation(summary = "Payouts in my scope by due date: today, this week, this month, overdue or all (PAY-03)")
    @GetMapping
    @PreAuthorize("hasAuthority('PAYOUT:VIEW')")
    PageResponse<PayoutResponse> list(@RequestParam(defaultValue = "ALL") PayoutService.View due,
            @RequestParam(required = false) UUID investorId, @RequestParam(required = false) UUID investmentId,
            @ParameterObject @PageableDefault(size = 50, sort = {"dueDate", "refNo"}, direction = Sort.Direction.ASC)
            Pageable pageable) {
        LocalDate today = payouts.today();
        Map<UUID, InvestorRef> names = new HashMap<>();
        return PageResponse.of(payouts.list(CurrentUser.require(), due, investorId, investmentId, pageable),
                p -> response(p, names, today));
    }

    @Operation(summary = "Mark paid: full amount, date, mode and UTR / cheque no. (PAY-02)")
    @PostMapping("/{id}/paid")
    @PreAuthorize("hasAuthority('PAYOUT:MARK_PAID') and hasAuthority('PAYOUT:VIEW')")
    PayoutResponse paid(@PathVariable UUID id, @Valid @RequestBody PaidRequest req) {
        Payout p = payouts.markPaid(CurrentUser.require(), id, req.paidOn(), req.mode(), req.ref(), req.remark());
        return response(p, new HashMap<>(), payouts.today());
    }

    private PayoutResponse response(Payout p, Map<UUID, InvestorRef> names, LocalDate today) {
        return PayoutResponse.of(p, names.computeIfAbsent(p.getInvestorId(), i -> investors.find(i).orElse(null)), today);
    }
}
