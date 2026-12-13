package com.busmate.user.profile;

import com.busmate.user.account.UserResponse;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The signed-in user's own account (docs/api/user-service.md, section 3). Every role may
 * use it. The user is the subject of the access token, never a value from the request.
 */
@RestController
@RequestMapping("/api/v1/users/me")
public class ProfileController {

    private final ProfileService profile;

    public ProfileController(ProfileService profile) {
        this.profile = profile;
    }

    @GetMapping
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return UserResponse.from(profile.get(userId(jwt)));
    }

    @PatchMapping
    public UserResponse rename(@AuthenticationPrincipal Jwt jwt, @RequestBody UpdateProfileRequest request) {
        return UserResponse.from(profile.rename(userId(jwt), request.fullName()));
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal Jwt jwt, @RequestBody ChangePasswordRequest request) {
        profile.changePassword(userId(jwt), request.currentPassword(), request.newPassword());
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
