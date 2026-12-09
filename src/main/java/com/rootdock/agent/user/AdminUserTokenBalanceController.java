package com.rootdock.agent.user;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/v1/balance/users")
public class AdminUserTokenBalanceController {
    private final UserTokenBalanceService balances;

    public AdminUserTokenBalanceController(UserTokenBalanceService balances) { this.balances = balances; }

    @GetMapping
    public List<UserTokenBalanceService.AdminBalanceResponse> users() { return balances.findAllWithEmail(); }

    @PutMapping("/{userId}")
    public UserTokenBalanceService.BalanceResponse update(@PathVariable String userId, @Valid @RequestBody UpdateBalanceRequest request) {
        return balances.updateBalance(userId, request.balance());
    }

    public record UpdateBalanceRequest(@NotNull @PositiveOrZero Long balance) {}
}
