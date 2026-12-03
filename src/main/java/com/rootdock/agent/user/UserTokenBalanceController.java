package com.rootdock.agent.user;

import com.rootdock.agent.security.UserRequestScope;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users/token-balance")
public class UserTokenBalanceController {
    private final UserTokenBalanceService balances;
    private final UserRequestScope user;
    public UserTokenBalanceController(UserTokenBalanceService balances, UserRequestScope user) {
        this.balances = balances;
        this.user = user;
    }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserTokenBalanceService.BalanceResponse create() {
        return balances.create(user.getUserId().toString());
    }
    @GetMapping
    public UserTokenBalanceService.BalanceResponse get() {
        return balances.get(user.getUserId().toString());
    }
    @PostMapping("/deduct")
    public UserTokenBalanceService.BalanceResponse deduct(@Valid @RequestBody DeductRequest request) {
        return balances.deduct(user.getUserId().toString(), request.amount());
    }
    public record DeductRequest(@NotNull @Positive Long amount) {}
}
