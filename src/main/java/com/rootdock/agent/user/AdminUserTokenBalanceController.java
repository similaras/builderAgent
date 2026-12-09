package com.rootdock.agent.user;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/v1/users")
public class AdminUserTokenBalanceController {
    private final UserTokenBalanceService balances;

    public AdminUserTokenBalanceController(UserTokenBalanceService balances) { this.balances = balances; }

    @GetMapping
    public List<UserTokenBalanceService.AdminBalanceResponse> users() { return balances.findAllWithEmail(); }
}
