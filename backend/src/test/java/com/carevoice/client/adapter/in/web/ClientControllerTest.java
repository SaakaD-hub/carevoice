package com.carevoice.client.adapter.in.web;

import com.carevoice.client.application.dto.ClientView;
import com.carevoice.client.application.dto.RegisterClientCommand;
import com.carevoice.client.application.service.ClientService;
import com.carevoice.shared.application.exception.ConcurrentUpdateException;
import com.carevoice.shared.application.exception.NotFoundException;
import com.carevoice.shared.domain.exception.DomainException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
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

@WebMvcTest(ClientController.class)
class ClientControllerTest {

    private static final UUID CLIENT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String REGISTER = """
            {"fullName":"Margaret Johnson","dateOfBirth":"1943-03-14","preferredLanguage":"en",
             "street":"12 Elm St","city":"Burlington","state":"MA","zip":"01803"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ClientService clients;

    @Test
    @DisplayName("registering a client returns 201 with its ID")
    void register201() throws Exception {
        given(clients.register(any(RegisterClientCommand.class))).willReturn(CLIENT);
        mvc.perform(post("/api/v1/clients").contentType(MediaType.APPLICATION_JSON).content(REGISTER))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(CLIENT.toString()));
        verify(clients).register(new RegisterClientCommand("Margaret Johnson", LocalDate.of(1943, 3, 14), "en",
                "12 Elm St", "Burlington", "MA", "01803"));
    }

    @Test
    @DisplayName("a request missing required fields returns 400 and never reaches the service")
    void invalidBody400() throws Exception {
        mvc.perform(post("/api/v1/clients").contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(clients);
    }

    @Test
    @DisplayName("an unsupported language from the domain returns 400")
    void unsupportedLanguage400() throws Exception {
        given(clients.register(any())).willThrow(new IllegalArgumentException("Unsupported language: de"));
        mvc.perform(post("/api/v1/clients").contentType(MediaType.APPLICATION_JSON).content(REGISTER))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("getting a client returns its view")
    void get200() throws Exception {
        given(clients.get(CLIENT)).willReturn(new ClientView(CLIENT, "Margaret Johnson", LocalDate.of(1943, 3, 14),
                "en", "12 Elm St, Burlington, MA 01803", "ACTIVE", null, List.of(), 0));
        mvc.perform(get("/api/v1/clients/{id}", CLIENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.version").value(0));
    }

    @Test
    @DisplayName("an unknown client returns 404")
    void unknown404() throws Exception {
        given(clients.get(CLIENT)).willThrow(new NotFoundException("Client", CLIENT));
        mvc.perform(get("/api/v1/clients/{id}", CLIENT))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("changing a client whose care ended returns 422 CLIENT_CARE_ENDED")
    void careEnded422() throws Exception {
        UUID nurse = UUID.randomUUID();
        willThrow(new DomainException("CLIENT_CARE_ENDED", "Care has ended for this client; no further changes"))
                .given(clients).assignPrimaryNurse(CLIENT, nurse);
        mvc.perform(put("/api/v1/clients/{id}/primary-nurse", CLIENT).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nurseId\":\"" + nurse + "\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("CLIENT_CARE_ENDED"));
    }

    @Test
    @DisplayName("a stale update returns 409")
    void stale409() throws Exception {
        willThrow(new ConcurrentUpdateException("Client", CLIENT)).given(clients).endCare(CLIENT);
        mvc.perform(post("/api/v1/clients/{id}/end-care", CLIENT))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
    }

    @Test
    @DisplayName("adding a family contact returns 201; too many contacts returns 422 TOO_MANY_CONTACTS")
    void addContact() throws Exception {
        String body = """
                {"name":"Ana Johnson","relationship":"daughter","language":"es","phone":"6175550101"}
                """;
        UUID contact = UUID.randomUUID();
        given(clients.addFamilyContact(eq(CLIENT), any())).willReturn(contact);
        mvc.perform(post("/api/v1/clients/{id}/family-contacts", CLIENT).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(contact.toString()));

        given(clients.addFamilyContact(eq(CLIENT), any()))
                .willThrow(new DomainException("TOO_MANY_CONTACTS", "A client can have at most 5 family contacts"));
        mvc.perform(post("/api/v1/clients/{id}/family-contacts", CLIENT).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("TOO_MANY_CONTACTS"));
    }
}
