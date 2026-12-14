import type { init } from "@sentry/nuxt";

const userIdentifyingKeys = ["forwarded", "-ip", "remote-", "via", "-user"];

export const sentryDataCollection = {
  userInfo: false,
  cookies: false,
  httpHeaders: {
    request: { deny: userIdentifyingKeys },
    response: { deny: userIdentifyingKeys },
  },
  httpBodies: [],
  urlQueryParams: { deny: userIdentifyingKeys },
  genAI: { inputs: false, outputs: false },
  databaseQueryData: false,
  graphQL: { document: false, variables: false },
  frameContextLines: 7,
} satisfies NonNullable<Parameters<typeof init>[0]["dataCollection"]>;
