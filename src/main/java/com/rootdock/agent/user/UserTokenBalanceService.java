package com.rootdock.agent.user;

import com.rootdock.agent.common.exceptions.ValidationException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.List;

@Service
public class UserTokenBalanceService {
    private final UserTokenBalanceDao balances;
    private final TokenBalanceInitializer initializer;
    public UserTokenBalanceService(UserTokenBalanceDao balances, TokenBalanceInitializer initializer) {
        this.balances = balances;
        this.initializer = initializer;
    }

    public void requirePositiveBalance(String userId) {
        var balance = balances.findByUserId(userId);
        if (balance.isEmpty()) {
            try {
                initializer.create(userId);
            } catch (DataIntegrityViolationException ex) {
                if (balances.findByUserId(userId).isEmpty()) throw ex;
            }
            balance = balances.findByUserId(userId);
        }
        if (balance.orElseThrow(() -> new IllegalStateException("Token balance could not be loaded")).getBalance() <= 0) {
            throw new ValidationException("TOKEN_EXCEEDED", "Token balance exceeded");
        }
    }

    @Transactional
    public BalanceResponse create(String userId) {
        try {
            return response(balances.insert(userId));
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Token balance already exists");
        }
    }
    @Transactional(readOnly = true)
    public BalanceResponse get(String userId) { return response(find(userId)); }
    @Transactional(readOnly = true)
    public List<AdminBalanceResponse> findAllWithEmail() {
        return balances.findAllWithEmail().stream()
                .map(item -> new AdminBalanceResponse(item.getUserId(), item.getBalance(), item.getCreatedAt(),
                        item.getUpdatedAt(), item.getAuthEmail())).toList();
    }
    @Transactional
    public BalanceResponse updateBalance(String userId, long balance) {
        if (balance < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Balance must not be negative");
        if (balances.updateBalance(userId, balance) == 0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Token balance not found");
        return response(find(userId));
    }
    @Transactional
    public BalanceResponse deduct(String userId, long amount) {
        if (amount <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Amount must be positive");
        if (balances.deduct(userId, amount) == 0) {
            find(userId);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient token balance");
        }
        return response(find(userId));
    }
    private UserTokenBalance find(String userId) {
        return balances.findByUserId(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Token balance not found"));
    }
    private static BalanceResponse response(UserTokenBalance balance) {
        return new BalanceResponse(balance.getUserId(), balance.getBalance(), balance.getCreatedAt(), balance.getUpdatedAt());
    }
    public record BalanceResponse(String userId, long balance, java.time.Instant createdAt, java.time.Instant updatedAt) {}
    public record AdminBalanceResponse(String userId, long balance, Instant createdAt, Instant updatedAt, String authEmail) {}
}
