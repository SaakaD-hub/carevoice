package com.carevoice.staff.adapter.in.web;

import com.carevoice.staff.application.dto.AideView;
import com.carevoice.staff.application.dto.NurseView;
import com.carevoice.staff.application.service.StaffService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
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

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** REST adapter for the staff module: aides, care assignment and nurses. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Staff", description = "Aides, care assignment and nurses")
class StaffController {

    private final StaffService staff;

    StaffController(StaffService staff) {
        this.staff = staff;
    }

    record HireAideRequest(@NotBlank @Size(max = 120) String name, @NotEmpty Set<String> languages) {
    }

    record HireNurseRequest(@NotBlank @Size(max = 120) String name, String phone, String email, UUID supervisorId) {
    }

    record OnCallRequest(boolean onCall) {
    }

    record SupervisorRequest(@NotNull UUID supervisorId) {
    }

    @PostMapping("/aides")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Hire an aide")
    Map<String, UUID> hireAide(@Valid @RequestBody HireAideRequest request) {
        return Map.of("id", staff.hireAide(request.name(), request.languages()));
    }

    @GetMapping("/aides/{aideId}")
    @Operation(summary = "Get an aide with assigned clients")
    AideView getAide(@PathVariable UUID aideId) {
        return staff.getAide(aideId);
    }

    @PostMapping("/aides/{aideId}/clients/{clientId}")
    @Operation(summary = "Assign a client to an aide (client must exist and be active)")
    void assign(@PathVariable UUID aideId, @PathVariable UUID clientId) {
        staff.assignClient(aideId, clientId);
    }

    @DeleteMapping("/aides/{aideId}/clients/{clientId}")
    @Operation(summary = "Remove a client from an aide")
    void unassign(@PathVariable UUID aideId, @PathVariable UUID clientId) {
        staff.unassignClient(aideId, clientId);
    }

    @PostMapping("/aides/{aideId}/deactivate")
    @Operation(summary = "Deactivate an aide (clears all assignments)")
    void deactivate(@PathVariable UUID aideId) {
        staff.deactivateAide(aideId);
    }

    @PostMapping("/nurses")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Hire a nurse, optionally with a supervisor")
    Map<String, UUID> hireNurse(@Valid @RequestBody HireNurseRequest request) {
        return Map.of("id", staff.hireNurse(request.name(), request.phone(), request.email(), request.supervisorId()));
    }

    @GetMapping("/nurses/{nurseId}")
    @Operation(summary = "Get a nurse")
    NurseView getNurse(@PathVariable UUID nurseId) {
        return staff.getNurse(nurseId);
    }

    @PutMapping("/nurses/{nurseId}/on-call")
    @Operation(summary = "Put a nurse on or off call")
    void onCall(@PathVariable UUID nurseId, @RequestBody OnCallRequest request) {
        staff.setOnCall(nurseId, request.onCall());
    }

    @PutMapping("/nurses/{nurseId}/supervisor")
    @Operation(summary = "Set the nurse's supervisor (next escalation level)")
    void supervisor(@PathVariable UUID nurseId, @Valid @RequestBody SupervisorRequest request) {
        staff.reportTo(nurseId, request.supervisorId());
    }
}
