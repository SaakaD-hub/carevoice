package com.carevoice.shared.adapter.in.web;

import com.carevoice.shared.application.exception.ConcurrentUpdateException;
import com.carevoice.shared.application.exception.NotFoundException;
import com.carevoice.shared.domain.exception.DomainException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ApiExceptionHandlerTest.ThrowingController.class)
@Import({ApiExceptionHandlerTest.ThrowingController.class, ApiExceptionHandler.class})
class ApiExceptionHandlerTest {

    static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    /** Test-only controller that throws each error type the handler maps. */
    @RestController
    @RequestMapping("/test/errors")
    static class ThrowingController {

        record Body(@NotBlank String name) {
        }

        @GetMapping("/rule")
        void rule() {
            throw new DomainException("GAP_ALREADY_RESOLVED", "The gap is already resolved");
        }

        @GetMapping("/missing")
        void missing() {
            throw new NotFoundException("Client", ID);
        }

        @GetMapping("/stale")
        void stale() {
            throw new ConcurrentUpdateException("Client", ID);
        }

        @GetMapping("/stale-spring")
        void staleSpring() {
            throw new OptimisticLockingFailureException("row version mismatch");
        }

        @GetMapping("/bad")
        void bad() {
            throw new IllegalArgumentException("Unsupported language: de");
        }

        @PostMapping("/body")
        void body(@Valid @RequestBody Body body) {
        }
    }

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("a broken business rule returns 422 with its code")
    void domainErrorIs422WithCode() throws Exception {
        mvc.perform(get("/test/errors/rule"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("GAP_ALREADY_RESOLVED"))
                .andExpect(jsonPath("$.type").value("https://carevoice.dev/problems/gap-already-resolved"))
                .andExpect(jsonPath("$.status").value(422));
    }

    @Test
    @DisplayName("a missing aggregate returns 404")
    void notFoundIs404() throws Exception {
        mvc.perform(get("/test/errors/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Client " + ID + " was not found"));
    }

    @Test
    @DisplayName("a stale update returns 409")
    void staleUpdateIs409() throws Exception {
        mvc.perform(get("/test/errors/stale"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        mvc.perform(get("/test/errors/stale-spring"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
    }

    @Test
    @DisplayName("malformed input returns 400")
    void badInputIs400() throws Exception {
        mvc.perform(get("/test/errors/bad"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("an invalid request body returns 400 naming the fields, not their values")
    void invalidBodyIs400() throws Exception {
        mvc.perform(post("/test/errors/body").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.fields[0]").value("name"));
    }
}
