import type { H3Event } from "h3";
import type { ServerResponse } from "node:http";
import { joinURL } from "ufo";

export function removeHopByHopHeaders(response: ServerResponse, upstreamHeaders: Headers) {
  const headers = new Set([
    "connection",
    "keep-alive",
    "proxy-authenticate",
    "proxy-authorization",
    "proxy-connection",
    "te",
    "trailer",
    "transfer-encoding",
    "upgrade",
    ...(upstreamHeaders
      .get("connection")
      ?.split(",")
      .map((header) => header.trim().toLowerCase()) ?? []),
  ]);
  for (const header of response.getHeaderNames()) {
    if (headers.has(header.toLowerCase())) {
      response.removeHeader(header);
    }
  }
}

export function proxyToBackend(event: H3Event) {
  const base = useRuntimeConfig().backendHost;
  const target = joinURL(base, event.path);
  return proxyRequest(event, target, {
    headers: { "Accept-Encoding": "gzip", Origin: base },
    fetchOptions: { redirect: "manual" },
    onResponse(event, response) {
      removeHopByHopHeaders(event.node.res, response.headers);
    },
  });
}
