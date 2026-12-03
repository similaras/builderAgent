package com.rootdock.agent.user;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TokenBalanceInitializer {
    private final UserTokenBalanceDao balances;
    public TokenBalanceInitializer(UserTokenBalanceDao balances) { this.balances = balances; }
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void create(String userId) { balances.insert(userId); }
}
