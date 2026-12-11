package com.carevoice.client.adapter.in.web;

import com.carevoice.client.application.dto.AddFamilyContactCommand;
import com.carevoice.client.application.dto.ClientView;
import com.carevoice.client.application.dto.RegisterClientCommand;
import com.carevoice.client.application.service.ClientService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * REST adapter for the client module. Request records check the shape of the input (400);
 * the domain checks the business rules (422 with a code).
 */
@RestController
@RequestMapping("/api/v1/clients")
@Tag(name = "Clients", description = "Clients, family contacts and consent")
class ClientController {

    private final ClientService clients;

    ClientController(ClientService clients) {
        this.clients = clients;
    }

    record RegisterClientRequest(@NotBlank @Size(max = 120) String fullName,
                                 @NotNull LocalDate dateOfBirth,
                                 @NotBlank String preferredLanguage,
                                 @NotBlank String street, @NotBlank String city,
                                 @NotBlank String state, @NotBlank String zip) {

        RegisterClientCommand toCommand() {
            return new RegisterClientCommand(fullName, dateOfBirth, preferredLanguage, street, city, state, zip);
        }
    }

    record AddressRequest(@NotBlank String street, @NotBlank String city, @NotBlank String state, @NotBlank String zip) {
    }

    record AssignNurseRequest(@NotNull UUID nurseId) {
    }

    record AddFamilyContactRequest(@NotBlank @Size(max = 120) String name,
                                   @NotBlank @Size(max = 40) String relationship,
                                   @NotBlank String language,
                                   String phone, String email) {

        AddFamilyContactCommand toCommand() {
            return new AddFamilyContactCommand(name, relationship, language, phone, email);
        }
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register a client")
    Map<String, UUID> register(@Valid @RequestBody RegisterClientRequest request) {
        return Map.of("id", clients.register(request.toCommand()));
    }

    @GetMapping("/{clientId}")
    @Operation(summary = "Get a client with family contacts")
    ClientView get(@PathVariable UUID clientId) {
        return clients.get(clientId);
    }

    @PutMapping("/{clientId}/address")
    @Operation(summary = "Change the client's address")
    void moveTo(@PathVariable UUID clientId, @Valid @RequestBody AddressRequest request) {
        clients.moveTo(clientId, request.street(), request.city(), request.state(), request.zip());
    }

    @PutMapping("/{clientId}/primary-nurse")
    @Operation(summary = "Assign the nurse who owns this client's escalations")
    void assignNurse(@PathVariable UUID clientId, @Valid @RequestBody AssignNurseRequest request) {
        clients.assignPrimaryNurse(clientId, request.nurseId());
    }

    @PostMapping("/{clientId}/end-care")
    @Operation(summary = "End care for the client (releases aide assignments)")
    void endCare(@PathVariable UUID clientId) {
        clients.endCare(clientId);
    }

    @PostMapping("/{clientId}/family-contacts")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a family contact (consent starts as no)")
    Map<String, UUID> addContact(@PathVariable UUID clientId, @Valid @RequestBody AddFamilyContactRequest request) {
        return Map.of("id", clients.addFamilyContact(clientId, request.toCommand()));
    }

    @PostMapping("/{clientId}/family-contacts/{contactId}/consent")
    @Operation(summary = "Record that the contact agreed to receive updates")
    void recordConsent(@PathVariable UUID clientId, @PathVariable UUID contactId) {
        clients.recordConsent(clientId, contactId);
    }

    @DeleteMapping("/{clientId}/family-contacts/{contactId}/consent")
    @Operation(summary = "Withdraw consent; no further updates are sent")
    void withdrawConsent(@PathVariable UUID clientId, @PathVariable UUID contactId) {
        clients.withdrawConsent(clientId, contactId);
    }

    @PostMapping("/{clientId}/family-contacts/{contactId}/primary")
    @Operation(summary = "Make this the primary family contact")
    void makePrimary(@PathVariable UUID clientId, @PathVariable UUID contactId) {
        clients.makePrimaryContact(clientId, contactId);
    }

    @DeleteMapping("/{clientId}/family-contacts/{contactId}")
    @Operation(summary = "Remove a family contact")
    void removeContact(@PathVariable UUID clientId, @PathVariable UUID contactId) {
        clients.removeFamilyContact(clientId, contactId);
    }
}
