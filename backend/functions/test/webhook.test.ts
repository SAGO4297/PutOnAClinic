import { createHmac } from "crypto";
import { describe, expect, it } from "vitest";
import { extractByNumber, extractMessages } from "../src/webhookPayload";
import { verifySignature } from "../src/whatsapp";

describe("webhook", () => {
  it("verifies Meta's signature", () => {
    const body = Buffer.from('{"a":1}');
    const sig = "sha256=" + createHmac("sha256", "secret").update(body).digest("hex");
    expect(verifySignature(body, sig, "secret")).toBe(true);
    expect(verifySignature(body, sig, "other")).toBe(false);
    expect(verifySignature(body, undefined, "secret")).toBe(false);
    expect(verifySignature(body, "sha256=abc", "secret")).toBe(false);
  });

  it("extracts text and list replies with profile names", () => {
    const payload = {
      entry: [{
        changes: [{
          value: {
            contacts: [{ wa_id: "919876543210", profile: { name: "Asha" } }],
            messages: [
              { from: "919876543210", type: "text", text: { body: "hi" } },
              { from: "919876543210", type: "interactive", interactive: { type: "list_reply", list_reply: { id: "day:2026-12-07", title: "Mon 7 Dec" } } },
            ],
          },
        }],
      }],
    };
    expect(extractMessages(payload)).toEqual([
      { from: "919876543210", profileName: "Asha", text: "hi", listReplyId: undefined },
      { from: "919876543210", profileName: "Asha", text: undefined, listReplyId: "day:2026-12-07" },
    ]);
    expect(extractMessages({ entry: [{ changes: [{ value: { statuses: [{}] } }] }] })).toEqual([]);
  });

  it("groups messages by the clinic number they were sent to", () => {
    const payload = {
      entry: [
        { changes: [{ value: { metadata: { phone_number_id: "111" }, messages: [{ from: "919800000001", type: "text", text: { body: "hi" } }] } }] },
        { changes: [{ value: { metadata: { phone_number_id: "222" }, messages: [{ from: "919800000002", type: "text", text: { body: "hello" } }] } }] },
        { changes: [{ value: { metadata: { phone_number_id: "111" }, statuses: [{}] } }] },
      ],
    };
    const batches = extractByNumber(payload);
    expect(batches.map((b) => [b.phoneNumberId, b.messages.map((m) => m.from)])).toEqual([
      ["111", ["919800000001"]],
      ["222", ["919800000002"]],
    ]);
  });
});
