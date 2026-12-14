import * as Sentry from "@sentry/nuxt";
import { bunHttpServerIntegration, bunServerIntegration } from "@sentry/bun";
import { sentryDataCollection } from "./shared/sentry-data-collection";

function init() {
  const {
    public: { sentry },
  } = useRuntimeConfig();
  if (!sentry.dsn) {
    console.warn("Sentry DSN not set, skipping Sentry initialization");
    return;
  }

  Sentry.init({
    dsn: sentry.dsn,
    environment: sentry.environment || "local",
    dataCollection: sentryDataCollection,

    integrations: typeof Bun === "undefined" ? [] : [bunServerIntegration(), bunHttpServerIntegration()],

    tracesSampleRate: Number(sentry.tracesSampleRate) || 1,
    tracePropagationTargets: [
      "http://localhost:3333",
      "https://hangar.papermc.dev",
      "https://hangar.papermc.io",
      "http://hangar-backend:8080",
      "http://localhost:8080",
    ],

    debug: sentry.debug,
  });
}

init();
