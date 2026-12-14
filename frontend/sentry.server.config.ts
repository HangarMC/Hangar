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

    tracePropagationTargets: sentry.tracePropagationTargets,
    tracesSampleRate: sentry.tracesSampleRate,

    debug: sentry.debug,
  });
}

init();
