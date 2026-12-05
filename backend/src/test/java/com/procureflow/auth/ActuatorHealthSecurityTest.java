package com.procureflow.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.DispatcherType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "management.endpoint.health.probes.enabled=true",
        "management.health.livenessstate.enabled=true",
        "management.health.readinessstate.enabled=true"
})
@AutoConfigureMockMvc
class ActuatorHealthSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void permitsHealthAndProbeEndpointsWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void permitsErrorDispatcherAndKeepsApiEndpointsAuthenticated() throws Exception {
        mockMvc.perform(get("/error").with(req -> {
            req.setDispatcherType(DispatcherType.ERROR);
            return req;
        })).andExpect(status().is5xxServerError());

        mockMvc.perform(get("/api/v1/vendors"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/actuator/beans"))
                .andExpect(status().isUnauthorized());
    }
}
