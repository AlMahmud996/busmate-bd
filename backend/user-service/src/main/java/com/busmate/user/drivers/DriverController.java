package com.busmate.user.drivers;

import com.busmate.user.domain.AccountStatus;
import com.busmate.user.web.PageResponse;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Driver accounts for operators (docs/api/user-service.md, section 3). SecurityConfig
 * lets only the role OPERATOR reach these paths. The operator is the subject of the
 * access token, never a value from the request.
 */
@RestController
@RequestMapping("/api/v1/users/drivers")
public class DriverController {

    private final DriverService drivers;

    public DriverController(DriverService drivers) {
        this.drivers = drivers;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DriverResponse create(@AuthenticationPrincipal Jwt jwt, @RequestBody CreateDriverRequest request) {
        return DriverResponse.from(drivers.create(operatorId(jwt), request.fullName(), request.phone(), request.password()));
    }

    @GetMapping
    public PageResponse<DriverResponse> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            @RequestParam(name = "status", required = false) AccountStatus status) {
        return PageResponse.of(drivers.list(operatorId(jwt), status, page, size), DriverResponse::from);
    }

    @PatchMapping("/{id}")
    public DriverResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable("id") UUID id,
            @RequestBody UpdateDriverRequest request) {
        return DriverResponse.from(drivers.update(operatorId(jwt), id, request.fullName(), request.status()));
    }

    private static UUID operatorId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
