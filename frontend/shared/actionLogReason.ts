export function formatActionLogReason(reason: string, isFlag: boolean, translate: (category: string) => string): string {
  if (!isFlag) return reason;
  const newline = reason.indexOf("\n");
  return newline === -1 ? reason : [translate(reason.slice(0, newline)), reason.slice(newline + 1)].filter(Boolean).join("\n");
}
