/**
 * Graph API calls used when a doctor connects their own WhatsApp number through Meta's
 * Embedded Signup. All of them run on the server; tokens never reach the app or the browser.
 */
export class MetaApi {
  constructor(
    private readonly appId: string,
    private readonly appSecret: string,
    private readonly version: string,
  ) {}

  private url(path: string) {
    return `https://graph.facebook.com/${this.version}/${path}`;
  }

  private async call<T>(method: "GET" | "POST", path: string, token: string | null, body?: unknown): Promise<T> {
    const res = await fetch(this.url(path), {
      method,
      headers: {
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...(body ? { "Content-Type": "application/json" } : {}),
      },
      body: body ? JSON.stringify(body) : undefined,
    });
    const text = await res.text();
    if (!res.ok) throw new Error(`Graph ${method} ${path.split("?")[0]} ${res.status}: ${text}`);
    return (text ? JSON.parse(text) : {}) as T;
  }

  /** Swaps the short-lived code from the signup popup (valid ~30 s) for the clinic's business token. */
  async exchangeCode(code: string): Promise<string> {
    const q = new URLSearchParams({ client_id: this.appId, client_secret: this.appSecret, code });
    const r = await this.call<{ access_token?: string }>("GET", `oauth/access_token?${q}`, null);
    if (!r.access_token) throw new Error("Code exchange returned no access_token");
    return r.access_token;
  }

  /**
   * Renews an expiring (60-day) business token; returns the new token and its lifetime in seconds.
   * Must run before the old token expires.
   */
  async refreshToken(token: string): Promise<{ token: string; expiresIn?: number }> {
    const q = new URLSearchParams({
      grant_type: "fb_exchange_token",
      client_id: this.appId,
      client_secret: this.appSecret,
      set_token_expires_in_60_days: "true",
      fb_exchange_token: token,
    });
    const r = await this.call<{ access_token?: string; expires_in?: number }>("GET", `oauth/access_token?${q}`, null);
    if (!r.access_token) throw new Error("Token refresh returned no access_token");
    return { token: r.access_token, expiresIn: r.expires_in };
  }

  /** WABA ids the token was granted, for when the popup didn't pass them back. */
  async grantedWabaIds(businessToken: string): Promise<string[]> {
    const q = new URLSearchParams({ input_token: businessToken, access_token: `${this.appId}|${this.appSecret}` });
    const r = await this.call<{ data?: { granular_scopes?: { scope: string; target_ids?: string[] }[] } }>("GET", `debug_token?${q}`, null);
    const scopes = r.data?.granular_scopes ?? [];
    const ids = scopes
      .filter((s) => s.scope === "whatsapp_business_management" || s.scope === "whatsapp_business_messaging")
      .flatMap((s) => s.target_ids ?? []);
    return [...new Set(ids)];
  }

  async phoneNumbers(wabaId: string, token: string): Promise<{ id: string; display_phone_number: string }[]> {
    const r = await this.call<{ data?: { id: string; display_phone_number: string }[] }>(
      "GET", `${wabaId}/phone_numbers?fields=id,display_phone_number`, token,
    );
    return r.data ?? [];
  }

  /** Makes Meta send this WABA's webhooks (incoming messages) to our app. */
  async subscribeApp(wabaId: string, token: string): Promise<void> {
    await this.call("POST", `${wabaId}/subscribed_apps`, token);
  }

  /** Registers the number for Cloud API; [pin] becomes its two-step verification PIN. */
  async registerNumber(phoneNumberId: string, pin: string, token: string): Promise<void> {
    await this.call("POST", `${phoneNumberId}/register`, token, { messaging_product: "whatsapp", pin });
  }

  /** Submits a utility template for Meta's review. An existing template with the same name is fine. */
  async createTemplate(wabaId: string, token: string, name: string, language: string, body: string, example: string[]): Promise<void> {
    try {
      await this.call("POST", `${wabaId}/message_templates`, token, {
        name,
        language,
        category: "UTILITY",
        components: [{ type: "BODY", text: body, example: { body_text: [example] } }],
      });
    } catch (e) {
      // 2388024: a template with this name and language already exists.
      if (!String(e).includes("2388024")) throw e;
    }
  }
}
