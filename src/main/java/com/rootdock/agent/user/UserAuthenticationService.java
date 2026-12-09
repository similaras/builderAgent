package com.rootdock.agent.user;

import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAuthenticationService {
    private final BuilderUserDao users;

    public UserAuthenticationService(BuilderUserDao users) { this.users = users; }

    @Transactional
    public UserResponse login(String userId, String userEmail) {
        var user = users.findByUserId(userId).orElseGet(() -> new BuilderUser(userId, userEmail));
        user.setAuthEmail(userEmail);
        user = users.save(user);
        return new UserResponse(user.getUserId(), user.getAuthEmail(), user.getCreatedAt());
    }

    public record UserResponse(String userId, String authEmail, Instant createdAt) {}
}
