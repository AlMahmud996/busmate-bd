package com.busmate.user.drivers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.busmate.user.domain.AccountStatus;
import com.busmate.user.domain.Role;
import com.busmate.user.domain.User;
import com.busmate.user.repository.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * The internal check for Trip Service, with no token, as the gateway never routes it.
 * Every test is rolled back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InternalDriverControllerTests {

    private static final String HASH = "x".repeat(60);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository users;

    @Test
    void anActiveDriverOfThatOperatorIsValidAndTheAnswerHasNothingElse() throws Exception {
        User operator = account(Role.OPERATOR, "+8801711600001", "Secret Operator Name", null);
        User driver = account(Role.DRIVER, "+8801711600002", "Secret Driver Name", operator.getId());

        MvcResult result = mvc.perform(check(driver.getId(), operator.getId()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).isEqualTo("{\"valid\":true}");
    }

    @Test
    void aDisabledDriverIsNotValid() throws Exception {
        User operator = account(Role.OPERATOR, "+8801711600003", "Operator", null);
        User driver = account(Role.DRIVER, "+8801711600004", "Driver", operator.getId());
        driver.setStatus(AccountStatus.DISABLED);
        users.saveAndFlush(driver);

        assertNotValid(driver.getId(), operator.getId());
    }

    @Test
    void anotherOperatorsDriverIsNotValid() throws Exception {
        User operatorA = account(Role.OPERATOR, "+8801711600005", "Operator A", null);
        User operatorB = account(Role.OPERATOR, "+8801711600006", "Operator B", null);
        User driver = account(Role.DRIVER, "+8801711600007", "Driver Of A", operatorA.getId());

        assertNotValid(driver.getId(), operatorB.getId());
    }

    @Test
    void anUnknownIdIsNotValid() throws Exception {
        assertNotValid(UUID.randomUUID(), UUID.randomUUID());
    }

    @Test
    void anAccountThatIsNotADriverIsNotValid() throws Exception {
        User operator = account(Role.OPERATOR, "+8801711600008", "Operator", null);
        User passenger = account(Role.PASSENGER, "+8801711600009", "A Passenger", null);

        assertNotValid(passenger.getId(), operator.getId());
        assertNotValid(operator.getId(), operator.getId());
    }

    @Test
    void aMissingOrMalformedParameterIs400() throws Exception {
        mvc.perform(get("/internal/v1/drivers/" + UUID.randomUUID() + "/validate"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        mvc.perform(get("/internal/v1/drivers/not-a-uuid/validate?operator_user_id=" + UUID.randomUUID()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        mvc.perform(get("/internal/v1/drivers/" + UUID.randomUUID() + "/validate?operator_user_id=nope"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    private void assertNotValid(UUID driverId, UUID operatorId) throws Exception {
        MvcResult result = mvc.perform(check(driverId, operatorId)).andExpect(status().isOk()).andReturn();
        assertThat(result.getResponse().getContentAsString()).isEqualTo("{\"valid\":false}");
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder check(UUID driverId, UUID operatorId) {
        return get("/internal/v1/drivers/" + driverId + "/validate").param("operator_user_id", operatorId.toString());
    }

    private User account(Role role, String phone, String name, UUID createdBy) {
        return users.saveAndFlush(new User(role, name, phone, null, HASH, createdBy));
    }
}
