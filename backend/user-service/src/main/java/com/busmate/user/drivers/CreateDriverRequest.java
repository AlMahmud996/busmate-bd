package com.busmate.user.drivers;

/**
 * The body of POST /api/v1/users/drivers (docs/api/user-service.md, section 4). The
 * operator chooses the first password and hands it to the driver.
 */
public record CreateDriverRequest(String fullName, String phone, String password) {

    /** Prints nothing, so the password cannot reach a log line through this object. */
    @Override
    public String toString() {
        return "CreateDriverRequest[]";
    }
}
