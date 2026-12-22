package io.papermc.hangar.controller.internal.projects;

import io.papermc.hangar.controller.helper.ControllerTest;
import io.papermc.hangar.controller.helper.TestData;
import io.papermc.hangar.db.dao.internal.table.NotificationsDAO;
import io.papermc.hangar.model.db.NotificationTable;
import io.papermc.hangar.model.internal.user.notifications.NotificationType;
import java.util.List;
import org.jdbi.v3.core.Jdbi;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NotificationStorageTest extends ControllerTest {

    @Autowired
    private NotificationsDAO notificationsDAO;

    @Autowired
    private Jdbi jdbi;

    @Test
    @Transactional
    void storesLongMessagesAndActionsForSingleAndBatchInserts() {
        final String[] message = {"notifications.project.visibilityChangedComment", "a".repeat(1000)};
        final String action = "a".repeat(300);
        final NotificationTable single = this.notificationsDAO.insert(
            new NotificationTable(TestData.USER_NORMAL.getId(), action, null, message, NotificationType.WARNING));
        final List<NotificationTable> batch = this.notificationsDAO.insert(List.of(
            new NotificationTable(TestData.USER_NORMAL.getId(), action, null, message, NotificationType.WARNING)));

        assertEquals(action, single.getAction());
        assertArrayEquals(message, single.getMessageArgs());
        assertEquals(action, batch.getFirst().getAction());
        assertArrayEquals(message, batch.getFirst().getMessageArgs());
    }

    @Test
    @Transactional
    void visibilityChangePersistsLongNotification() throws Exception {
        final String reason = "a".repeat(1000);
        this.mockMvc.perform(post("/api/internal/projects/visibility/" + TestData.PROJECT.getProjectId())
                .with(this.apiKey(TestData.KEY_ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"visibility\":\"needsChanges\",\"comment\":\"" + reason + "\"}"))
            .andExpect(status().isOk());

        final int count = this.jdbi.withHandle(handle -> handle.createQuery(
                "SELECT count(*) FROM notifications WHERE message_args[1] = 'notifications.project.visibilityChangedComment' AND message_args[4] = :reason")
            .bind("reason", reason)
            .mapTo(int.class)
            .one());
        assertTrue(count > 0);
    }
}
