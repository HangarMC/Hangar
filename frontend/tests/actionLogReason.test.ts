import assert from "node:assert/strict";
import test from "node:test";
import { formatActionLogReason } from "../shared/actionLogReason.ts";

const translateCategory = (category: string) => (category === "project.flag.flags.spam" ? "Spam" : category);
const translateUnexpectedly = () => "translated";

test("translates the flag category while preserving the report comment", () => {
  assert.equal(formatActionLogReason("project.flag.flags.spam\nfirst line\nsecond line", true, translateCategory), "Spam\nfirst line\nsecond line");
  assert.equal(formatActionLogReason("project.flag.flags.spam\n", true, translateCategory), "Spam");
});

test("leaves non-flag reasons and unstructured flag reasons unchanged", () => {
  assert.equal(formatActionLogReason("first line\nsecond line", false, translateUnexpectedly), "first line\nsecond line");
  assert.equal(formatActionLogReason("legacy reason", true, translateUnexpectedly), "legacy reason");
});
