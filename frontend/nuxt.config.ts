import { fileURLToPath } from "node:url";
import IconsResolver from "unplugin-icons/resolver";
// import EslintPlugin from "vite-plugin-eslint";
import Components from "unplugin-vue-components/vite";
import { defineNuxtConfig } from "nuxt/config";
import devtoolsJson from "vite-plugin-devtools-json";

// noinspection ES6PreferShortImport
import { loadLocales } from "./app/i18n/i18n-util";

const isAot = process.env.HANGAR_AOT === "true";

// https://v3.nuxtjs.org/api/configuration/nuxt.config
export default defineNuxtConfig({
  telemetry: false,
  compatibilityDate: "2026-12-13",
  components: [
    {
      path: "~/components",
      pathPrefix: false,
    },
  ],
  imports: {
    dirs: ["store"],
    presets: [
      {
        from: "@vuelidate/core",
        imports: ["useVuelidate"],
      },
    ],
  },
  app: {
    pageTransition: {
      name: "page",
      // in-out orphans pages: entering through Suspense never completes, so the old page never leaves
      mode: "out-in",
    },
  },
  runtimeConfig: {
    backendHost: "",
    public: {
      host: "",
      allowIndexing: "",
      umamiWebsiteId: "",
      sentry: {
        dsn: "",
        environment: "",
        tracePropagationTargets: [
          "https://localhost:3333",
          "https://hangar.papermc.dev",
          "https://hangar.papermc.io",
          "https://hangar-backend:8080",
          "https://localhost:8080",
        ],
        debug: false,
        tracesSampleRate: 1,
      },
    },
  },
  modules: [
    "@unocss/nuxt",
    "@pinia/nuxt",
    "@vueuse/nuxt",
    "@nuxt/eslint",
    "@nuxtjs/i18n",
    "@sentry/nuxt/module",
    "@nuxtjs/turnstile",
    "floating-vue/nuxt",
    "unplugin-icons/nuxt",
    [
      "./modules/backendData",
      {
        serverUrl: process.env.BACKEND_DATA_HOST,
      },
    ],
    "./modules/componentsFix",
  ],
  i18n: {
    vueI18n: "../app/i18n/i18n.config.ts",
    strategy: "no_prefix",
    langDir: "../app/i18n/locales/processed",
    defaultLocale: "en",
    locales: loadLocales(),
    detectBrowserLanguage: false,
  },
  vite: {
    plugins: [
      // https://github.com/antfu/unplugin-vue-components
      Components({
        // auto import icons
        resolvers: [
          // https://github.com/antfu/vite-plugin-icons
          IconsResolver({
            prefix: "icon",
            enabledCollections: ["mdi"],
          }),
        ],
        dts: "types/generated/icons.d.ts",
      }),
      // https://github.com/ChromeDevTools/vite-plugin-devtools-json
      devtoolsJson(),
    ],
    ssr: {
      // Workaround until they support native ESM
      noExternal: ["vue3-popper"],
    },
    css: {
      preprocessorOptions: {
        scss: {
          silenceDeprecations: ["legacy-js-api"],
        },
      },
    },
    optimizeDeps: {
      include: [
        "@headlessui/vue",
        "@vue/devtools-core",
        "@vuelidate/core",
        "@vuelidate/validators",
        "accept-language-parser", // CJS
        "axios",
        "debug", // CJS
        "dompurify",
        "easymde", // CJS
        "filesize",
        "github-slugger",
        "jwt-decode",
        "lodash-es",
        "marked",
        "marked-alert",
        "marked-extended-tables", // CJS
        "marked-linkify-it",
        "nprogress", // CJS
        "prismjs", // CJS
        "qs", // CJS
        "rapidoc", // CJS
        "universal-cookie",
      ],
    },
  },
  build: {
    transpile: ["form-data"],
  },
  experimental: {
    writeEarlyHints: false,
    componentIslands: true,
    asyncContext: true,
    typedPages: true,
    viteEnvironmentApi: true,
  },
  typescript: {
    typeCheck: "build",
    tsConfig: {
      compilerOptions: {
        types: ["bun"],
        strictNullChecks: true,
        noUnusedLocals: true,
      },
    },
  },
  devtools: {
    enabled: true,

    timeline: {
      enabled: true,
    },
  },
  nitro: {
    preset: "bun",
    compressPublicAssets: true,
    timing: false,
    ...(isAot && {
      noExternals: true,
      inlineDynamicImports: true,
      serveStatic: "inline" as const,
      // Keep jsdom's optional native dependencies out of Nitro's bundle.
      rollupConfig: { external: ["jsdom"] },
      // Nitro's debug shim breaks CommonJS consumers when bundled.
      alias: { debug: fileURLToPath(import.meta.resolve("debug")) },
    }),
  },
  hooks: {
    "nitro:init"(nitro) {
      if (nitro.options.preset === "bun") {
        // Bun resolves Node exports, but Nitro's Bun preset also traces worker exports.
        nitro.options.exportConditions = nitro.options.exportConditions?.filter((condition) => condition !== "worker");
      }
    },
  },
  sourcemap: {
    // Inlining the Nitro server produces conflicting source maps.
    server: !isAot,
    client: true,
  },
  vue: {
    compilerOptions: {
      isCustomElement: (tag) => ["lottie-player", "rapi-doc"].includes(tag),
    },
  },
  // cache statics for a year
  routeRules: {
    "/_nuxt/**": cache(),
    "/**/*.js": cache(),
    "/**/*.mjs": cache(),
    "/**/*.css": cache(),
    "/**/*.json": cache(),
    "/**/*.xml": cache(),
    "/**/*.svg": cache(),
  },
});

function cache() {
  return { headers: { "Cache-Control": "max-age=31536000, immutable" } };
}
