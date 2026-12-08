import { createHmac, timingSafeEqual } from "crypto";

/** What the booking and reminder logic needs from WhatsApp. Faked in tests. */
export interface Messenger {
  sendText(to: string, body: string): Promise<void>;
  sendList(to: string, list: ListMessage): Promise<void>;
  sendTemplate(to: string, name: string, language: string, bodyParams: string[]): Promise<void>;
}

export interface ListRow {
  id: string; // max 200 chars
  title: string; // max 24 chars
  description?: string; // max 72 chars
}

export interface ListMessage {
  body: string;
  button: string; // max 20 chars
  sectionTitle: string; // max 24 chars
  rows: ListRow[]; // max 10
}

/**
 * Checks Meta's X-Hub-Signature-256 header (HMAC-SHA256 of the raw body with the app secret),
 * so only genuine WhatsApp webhooks are processed.
 */
export function verifySignature(rawBody: Buffer, header: string | undefined, appSecret: string): boolean {
  if (!header || !header.startsWith("sha256=")) return false;
  const expected = createHmac("sha256", appSecret).update(rawBody).digest("hex");
  const given = header.slice("sha256=".length);
  if (given.length !== expected.length) return false;
  return timingSafeEqual(Buffer.from(given, "hex"), Buffer.from(expected, "hex"));
}

const clip = (s: string, n: number) => (s.length <= n ? s : s.slice(0, n - 1) + "…");

/** Minimal WhatsApp Cloud API client (Graph API "messages" endpoint). */
export class CloudApiMessenger implements Messenger {
  constructor(
    private readonly phoneNumberId: string,
    private readonly accessToken: string,
    private readonly apiVersion: string,
  ) {}

  async sendText(to: string, body: string): Promise<void> {
    await this.post({ to, type: "text", text: { body, preview_url: false } });
  }

  async sendList(to: string, list: ListMessage): Promise<void> {
    await this.post({
      to,
      type: "interactive",
      interactive: {
        type: "list",
        body: { text: clip(list.body, 1024) },
        action: {
          button: clip(list.button, 20),
          sections: [
            {
              title: clip(list.sectionTitle, 24),
              rows: list.rows.slice(0, 10).map((r) => ({
                id: r.id,
                title: clip(r.title, 24),
                ...(r.description ? { description: clip(r.description, 72) } : {}),
              })),
            },
          ],
        },
      },
    });
  }

  async sendTemplate(to: string, name: string, language: string, bodyParams: string[]): Promise<void> {
    await this.post({
      to,
      type: "template",
      template: {
        name,
        language: { code: language },
        components: [{ type: "body", parameters: bodyParams.map((text) => ({ type: "text", text })) }],
      },
    });
  }

  private async post(message: Record<string, unknown>): Promise<void> {
    const url = `https://graph.facebook.com/${this.apiVersion}/${this.phoneNumberId}/messages`;
    const res = await fetch(url, {
      method: "POST",
      headers: { Authorization: `Bearer ${this.accessToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({ messaging_product: "whatsapp", recipient_type: "individual", ...message }),
    });
    if (!res.ok) {
      throw new Error(`WhatsApp API ${res.status}: ${await res.text()}`);
    }
  }
}
