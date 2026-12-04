import { IncomingMessage } from "./booking";

/** Pulls the messages we care about out of Meta's webhook payload (statuses etc. are ignored). */
export function extractMessages(body: unknown): IncomingMessage[] {
  const out: IncomingMessage[] = [];
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  const entries = (body as any)?.entry ?? [];
  for (const entry of entries) {
    for (const change of entry?.changes ?? []) {
      const value = change?.value ?? {};
      const names = new Map<string, string>();
      for (const c of value.contacts ?? []) if (c?.wa_id) names.set(c.wa_id, c?.profile?.name ?? "");
      for (const m of value.messages ?? []) {
        if (!m?.from) continue;
        out.push({
          from: m.from,
          profileName: names.get(m.from) || undefined,
          text: m.type === "text" ? m.text?.body : undefined,
          listReplyId: m.type === "interactive" ? (m.interactive?.list_reply?.id ?? m.interactive?.button_reply?.id) : undefined,
        });
      }
    }
  }
  return out;
}
