package io.papermc.hangar.controller.internal.projects;

import io.papermc.hangar.model.common.projects.Visibility;
import io.papermc.hangar.model.internal.api.requests.projects.VisibilityChangeForm;
import io.papermc.hangar.service.internal.admin.FlagService;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NotificationInputTest {

    @Test
    void visibilityCommentIsLimitedTo1000Characters() {
        try (final var factory = Validation.buildDefaultValidatorFactory()) {
            final var validator = factory.getValidator();
            assertTrue(validator.validate(new VisibilityChangeForm(Visibility.NEEDSCHANGES, "a".repeat(1000))).isEmpty());
            assertFalse(validator.validate(new VisibilityChangeForm(Visibility.NEEDSCHANGES, "a".repeat(1001))).isEmpty());
            assertTrue(validator.validate(new VisibilityChangeForm(Visibility.PUBLIC, null)).isEmpty());
        }
    }

    @Test
    void reportNotificationEndpointValidatesContent() throws Exception {
        final FlagService service = mock(FlagService.class);
        final var mvc = MockMvcBuilders.standaloneSetup(new FlagController(service)).build();
        final String content = "a".repeat(1000);
        mvc.perform(post("/api/internal/flags/1/notify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"warning\":true,\"toReporter\":true,\"content\":\"" + content + "\"}"))
            .andExpect(status().isOk());
        verify(service).notifyParty(1, true, true, content);

        final FlagService rejectedService = mock(FlagService.class);
        final var rejectedMvc = MockMvcBuilders.standaloneSetup(new FlagController(rejectedService)).build();
        rejectedMvc.perform(post("/api/internal/flags/1/notify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"" + "a".repeat(1001) + "\"}"))
            .andExpect(status().isBadRequest());
        rejectedMvc.perform(post("/api/internal/flags/1/notify").contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(rejectedService);
    }
}
