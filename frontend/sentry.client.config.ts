import * as Sentry from "@sentry/nuxt";
import { sentryDataCollection } from "./shared/sentry-data-collection";

function init() {
  const router = useRouter();
  const {
    public: { sentry },
  } = useRuntimeConfig();

  if (!sentry.dsn) {
    return;
  }

  Sentry.init({
    dsn: sentry.dsn,
    environment: sentry.environment,
    dataCollection: sentryDataCollection,
    integrations: [
      // oxlint-disable-next-line import/namespace
      Sentry.browserTracingIntegration({ router }),
      // oxlint-disable-next-line import/namespace
      Sentry.userTimingIntegration(),
      // oxlint-disable-next-line import/namespace
      Sentry.piniaIntegration(usePinia(), {}),
    ],

    tracePropagationTargets: sentry.tracePropagationTargets,
    tracesSampleRate: sentry.tracesSampleRate,

    replaysSessionSampleRate: 0.1,
    replaysOnErrorSampleRate: 1,

    debug: sentry.debug,
  });
}

init();
