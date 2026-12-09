package com.rootdock.agent.user;

import com.rootdock.agent.security.UserRequestScope;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
public class UserAuthenticationController {
    private final UserAuthenticationService authentication;
    private final UserRequestScope user;

    public UserAuthenticationController(UserAuthenticationService authentication, UserRequestScope user) {
        this.authentication = authentication;
        this.user = user;
    }

    @PostMapping("/login")
    public UserAuthenticationService.UserResponse login(@Valid @RequestBody LoginRequest request) {
        return authentication.login(user.getUserId().toString(), request.userEmail());
    }

    public record LoginRequest(@NotBlank @Email @Size(max = 254) String userEmail) {}
}
