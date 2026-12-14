import * as Sentry from "@sentry/nuxt";
import type { RouteLocationNormalizedLoaded } from "vue-router";

// this overrides the default sentry nuxt integration to look nicer
export default defineNuxtPlugin((nitro) => {
  nitro.hooks.hook("app:rendered", (ctx) => {
    const activeSpan = Sentry.getActiveSpan();
    const route = ctx.ssrContext?.nuxt._route as RouteLocationNormalizedLoaded | undefined;
    if (!activeSpan || !route?.name) {
      return;
    }
    const rootSpan = Sentry.getRootSpan(activeSpan);
    if (!rootSpan) {
      return;
    }
    Sentry.updateSpanName(rootSpan, "Route " + String(route.name));
    rootSpan.setAttributes({
      "sentry.segment.name.source": "route",
      "http.route": route.name,
      "span.description":
        "Route Rendered: " +
        route.name +
        " " +
        (route.params
          ? Object.keys(route.params)
              .map((key) => `${key}=${route.params[key as never]}`)
              .join(", ")
          : ""),
    });
  });
});
