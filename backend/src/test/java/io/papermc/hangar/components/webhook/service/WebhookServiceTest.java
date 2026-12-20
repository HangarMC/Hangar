package io.papermc.hangar.components.webhook.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.papermc.hangar.components.webhook.model.DiscordWebhook;
import io.papermc.hangar.components.webhook.model.event.ProjectPublishedEvent;
import io.papermc.hangar.components.webhook.model.event.VersionPublishedEvent;
import io.papermc.hangar.components.webhook.model.event.WebhookEvent;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class WebhookServiceTest {

    private final WebhookService service = new WebhookService(null, null, new ObjectMapper(), null);

    @Test
    void escapesProjectAnnouncementMarkdown() {
        final String tagline = "**bold** _italic_ ~~strike~~ ||spoiler|| `code` [link](https://example.com)\n"
            + "# heading\n- item\n1. item\n> quote\n\\*escaped*";
        final DiscordWebhook payload = this.discordPayload("discord_project", project(tagline));

        Assertions.assertEquals(
            "\\*\\*bold\\*\\* \\_italic\\_ \\~\\~strike\\~\\~ \\|\\|spoiler\\|\\| \\`code\\` \\[link](https://example.com)\n"
                + "\\# heading\n\\- item\n1\\. item\n\\> quote\n\\\\\\*escaped\\*",
            payload.embeds().get(0).get("description").asText()
        );
    }

    @Test
    void preservesPlainAndMissingProjectDescriptions() {
        final DiscordWebhook plain = this.discordPayload("discord_project", project("A simple tagline, v1.2 - with punctuation!"));
        final DiscordWebhook missing = this.discordPayload("discord_project", project(null));

        Assertions.assertEquals("A simple tagline, v1.2 - with punctuation!", plain.embeds().get(0).get("description").asText());
        Assertions.assertEquals("", missing.embeds().get(0).get("description").asText());
    }

    @Test
    void preservesVersionAndRestDescriptions() {
        final String description = "**bold** [link](https://example.com)";
        final VersionPublishedEvent version = new VersionPublishedEvent("author", "name", "avatar", "url", "1", description, List.of("Paper"));
        final ProjectPublishedEvent project = project(description);

        Assertions.assertEquals(description, this.discordPayload("discord_version", version).embeds().get(0).get("description").asText());
        Assertions.assertSame(project, ReflectionTestUtils.invokeMethod(this.service, "buildPayload", "rest", project));
    }

    private DiscordWebhook discordPayload(final String type, final WebhookEvent event) {
        return ReflectionTestUtils.invokeMethod(this.service, "buildPayload", type, event);
    }

    private static ProjectPublishedEvent project(final String description) {
        return new ProjectPublishedEvent("author", "name", "avatar", "url", description, List.of("Paper"));
    }
}
