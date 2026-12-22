package io.papermc.hangar.model.internal.api.requests.admin;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReportNotificationForm(boolean warning, boolean toReporter, @NotNull @Size(max = 1000) String content) {
}
