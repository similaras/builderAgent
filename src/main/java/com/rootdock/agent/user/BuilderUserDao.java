package com.rootdock.agent.user;

import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class BuilderUserDao {
    private final BuilderUserRepository users;

    public BuilderUserDao(BuilderUserRepository users) { this.users = users; }
    public Optional<BuilderUser> findByUserId(String userId) { return users.findByUserId(userId); }
    public BuilderUser save(BuilderUser user) { return users.saveAndFlush(user); }
}
