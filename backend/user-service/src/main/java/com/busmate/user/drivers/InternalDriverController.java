package com.busmate.user.drivers;

import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The call Trip Service makes when an operator assigns a driver to a trip
 * (docs/api/user-service.md, section 6). It is never routed by the gateway. In v1 the
 * service itself leaves /internal/** open, which is to be recorded in an ADR.
 */
@RestController
@RequestMapping("/internal/v1/drivers")
public class InternalDriverController {

    private final DriverService drivers;

    public InternalDriverController(DriverService drivers) {
        this.drivers = drivers;
    }

    /** Yes or no, and nothing else: no name, no phone, and no reason for a no. */
    @GetMapping("/{driverId}/validate")
    public Validation validate(@PathVariable("driverId") UUID driverId,
            @RequestParam("operator_user_id") UUID operatorUserId) {
        return new Validation(drivers.isActiveDriverOf(driverId, operatorUserId));
    }

    public record Validation(boolean valid) {
    }
}
