package com.carevoice.staff.adapter.in.web;

import com.carevoice.shared.application.exception.ConcurrentUpdateException;
import com.carevoice.shared.application.exception.NotFoundException;
import com.carevoice.shared.domain.exception.DomainException;
import com.carevoice.staff.application.dto.AideView;
import com.carevoice.staff.application.service.StaffService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StaffController.class)
class StaffControllerTest {

    private static final UUID AIDE = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID CLIENT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID NURSE = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private StaffService staff;

    @Test
    @DisplayName("hiring an aide returns 201 with its ID")
    void hireAide201() throws Exception {
        given(staff.hireAide(eq("Rosa Diaz"), any())).willReturn(AIDE);
        mvc.perform(post("/api/v1/aides").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Rosa Diaz\",\"languages\":[\"en\",\"es\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(AIDE.toString()));
        verify(staff).hireAide("Rosa Diaz", Set.of("en", "es"));
    }

    @Test
    @DisplayName("hiring an aide without languages returns 400")
    void hireAideWithoutLanguages400() throws Exception {
        mvc.perform(post("/api/v1/aides").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Rosa Diaz\",\"languages\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields[0]").value("languages"));
        verifyNoInteractions(staff);
    }

    @Test
    @DisplayName("assigning a client returns 200")
    void assign200() throws Exception {
        mvc.perform(post("/api/v1/aides/{a}/clients/{c}", AIDE, CLIENT)).andExpect(status().isOk());
        verify(staff).assignClient(AIDE, CLIENT);
    }

    @Test
    @DisplayName("assigning a client whose care ended returns 422 CLIENT_NOT_ACTIVE")
    void assignEnded422() throws Exception {
        willThrow(new DomainException("CLIENT_NOT_ACTIVE", "Care has ended for this client; it cannot be assigned"))
                .given(staff).assignClient(AIDE, CLIENT);
        mvc.perform(post("/api/v1/aides/{a}/clients/{c}", AIDE, CLIENT))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("CLIENT_NOT_ACTIVE"));
    }

    @Test
    @DisplayName("assigning an unknown client returns 404")
    void assignUnknown404() throws Exception {
        willThrow(new NotFoundException("Client", CLIENT)).given(staff).assignClient(AIDE, CLIENT);
        mvc.perform(post("/api/v1/aides/{a}/clients/{c}", AIDE, CLIENT))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("a stale aide update returns 409")
    void stale409() throws Exception {
        willThrow(new ConcurrentUpdateException("Aide", AIDE)).given(staff).deactivateAide(AIDE);
        mvc.perform(post("/api/v1/aides/{a}/deactivate", AIDE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
    }

    @Test
    @DisplayName("getting an aide returns its assignments")
    void getAide200() throws Exception {
        given(staff.getAide(AIDE)).willReturn(new AideView(AIDE, "Rosa Diaz", Set.of("en"), true, Set.of(CLIENT), 3));
        mvc.perform(get("/api/v1/aides/{a}", AIDE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedClients[0]").value(CLIENT.toString()))
                .andExpect(jsonPath("$.version").value(3));
    }

    @Test
    @DisplayName("a nurse supervising themselves returns 422 SELF_SUPERVISION")
    void selfSupervision422() throws Exception {
        willThrow(new DomainException("SELF_SUPERVISION", "A nurse cannot supervise themselves"))
                .given(staff).reportTo(NURSE, NURSE);
        mvc.perform(put("/api/v1/nurses/{n}/supervisor", NURSE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supervisorId\":\"" + NURSE + "\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("SELF_SUPERVISION"));
    }

    @Test
    @DisplayName("hiring a nurse returns 201; going on call returns 200")
    void nurse() throws Exception {
        given(staff.hireNurse("Nina Park", "6175550199", null, null)).willReturn(NURSE);
        mvc.perform(post("/api/v1/nurses").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Nina Park\",\"phone\":\"6175550199\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(NURSE.toString()));
        mvc.perform(put("/api/v1/nurses/{n}/on-call", NURSE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"onCall\":true}"))
                .andExpect(status().isOk());
        verify(staff).setOnCall(NURSE, true);
    }
}
