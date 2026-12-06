package com.rootdock.agent.user;

import com.rootdock.agent.security.UserRequestScope;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users/token-balance")
public class UserTokenBalanceController {
    private final UserTokenBalanceService balances;
    private final UserRequestScope user;
    private final UserTokenOrderService orders;
    public UserTokenBalanceController(UserTokenBalanceService balances, UserRequestScope user, UserTokenOrderService orders) {
        this.balances = balances;
        this.user = user;
        this.orders = orders;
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
    @PostMapping("/order/create")
    @ResponseStatus(HttpStatus.CREATED)
    public UserTokenOrderService.OrderResponse createOrder(@Valid @RequestBody CreateOrderRequest request) {
        return orders.create(user.getUserId().toString(), request.orderNumber(), request.tokens());
    }
    public record DeductRequest(@NotNull @Positive Long amount) {}
    public record CreateOrderRequest(@NotBlank @Size(max = 128) String orderNumber, @NotNull @Positive Long tokens) {}
}
