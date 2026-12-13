package com.busmate.user.profile;

/**
 * The body of PATCH /api/v1/users/me (docs/api/user-service.md, section 4). Only the
 * name can be changed in v1. Any other field in the body is ignored.
 */
public record UpdateProfileRequest(String fullName) {
}
