package com.rootdock.agent.user;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Optional;
import java.util.List;
import org.springframework.stereotype.Repository;
import org.springframework.beans.factory.annotation.Value;

@Repository
public class UserTokenBalanceDao {
    private final UserTokenBalanceRepository repository;
    private final EntityManager entityManager;
    private final long defaultBalance;
    public UserTokenBalanceDao(UserTokenBalanceRepository repository, EntityManager entityManager,
                               @Value("${tokens.default-balance:5000}") long defaultBalance) {
        if (defaultBalance < 0) throw new IllegalArgumentException("tokens.default-balance must not be negative");
        this.defaultBalance = defaultBalance;
        this.repository = repository;
        this.entityManager = entityManager;
    }
    public UserTokenBalance insert(String userId) {
        var balance = new UserTokenBalance(userId, defaultBalance);
        entityManager.persist(balance);
        entityManager.flush();
        return balance;
    }
    public Optional<UserTokenBalance> findByUserId(String userId) { return repository.findById(userId); }
    public List<UserTokenBalanceRepository.AdminBalanceView> findAllWithEmail() { return repository.findAllWithEmail(); }
    public int charge(String userId, long amount) { return repository.charge(userId, amount, Instant.now()); }
    public int deduct(String userId, long amount) { return repository.deduct(userId, amount, Instant.now()); }
    public int add(String userId, long amount) { return repository.add(userId, amount, Instant.now()); }
    public int updateBalance(String userId, long balance) { return repository.updateBalance(userId, balance, Instant.now()); }
}
