package com.rootdock.agent.jobs;

import com.rootdock.agent.user.UserTokenBalanceDao;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JobCompletionService {
    private final long tokenCost;
    private final JobBuilderDao jobs;
    private final UserTokenBalanceDao balances;

    public JobCompletionService(JobBuilderDao jobs, UserTokenBalanceDao balances,
                                @Value("${tokens.job-cost:1000}") long tokenCost) {
        if (tokenCost < 0) throw new IllegalArgumentException("tokens.job-cost must not be negative");
        this.tokenCost = tokenCost;
        this.jobs = jobs;
        this.balances = balances;
    }

    @Transactional
    public void complete(UUID id, String userId, String version, String workspace, String result, boolean chargeTokens) {
        if (jobs.complete(id, userId, version, workspace, result) != 1) {
            throw new IllegalStateException("Running job not found");
        }
        if (chargeTokens && balances.charge(userId, tokenCost) != 1) {
            throw new IllegalStateException("User token balance not found");
        }
    }
}
