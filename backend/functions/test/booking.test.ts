import { DateTime } from "luxon";
import { describe, expect, it } from "vitest";
import { DOCTOR_ALERT_TEMPLATE, handleIncoming } from "../src/booking";
import { sendDueReminders, REMINDER_TEMPLATE } from "../src/reminders";
import { DEFAULT_SETTINGS } from "../src/types";
import { FakeMessenger, MemoryStore } from "./fakes";

const zone = "Asia/Kolkata";
const now = DateTime.fromISO("2026-12-04T11:00", { zone }).toMillis();
const patient = "919876543210";

function setup() {
  const store = new MemoryStore({ ...DEFAULT_SETTINGS, clinicName: "Sunrise Clinic", doctorWhatsApp: "+919999988888" });
  const wa = new FakeMessenger();
  return { store, wa };
}

describe("WhatsApp booking", () => {
  it("offers days when a patient says hi", async () => {
    const { store, wa } = setup();
    await handleIncoming({ from: patient, profileName: "Asha", text: "hi" }, store, wa, now);
    const msg = wa.last();
    expect(msg.kind).toBe("list");
    if (msg.kind !== "list") return;
    expect(msg.list.body).toContain("Hello Asha");
    expect(msg.list.rows[0].id).toBe("day:2026-12-04");
    expect(msg.list.rows.length).toBeLessThanOrEqual(10);
  });

  it("pages times with at most 10 rows", async () => {
    const { store, wa } = setup();
    await handleIncoming({ from: patient, listReplyId: "day:2026-12-07" }, store, wa, now);
    const msg = wa.last();
    if (msg.kind !== "list") throw new Error("expected list");
    expect(msg.list.rows.length).toBe(10);
    expect(msg.list.rows[9].id).toBe("more:2026-12-07:9");
  });

  it("books a slot, creates the patient and alerts the doctor", async () => {
    const { store, wa } = setup();
    await handleIncoming({ from: patient, profileName: "Asha", listReplyId: "slot:2026-12-07T10:00" }, store, wa, now);

    const appt = store.appointments.get("2026-12-07T10:00")!;
    expect(appt.patientPhone).toBe("+919876543210");
    expect(appt.patientName).toBe("Asha");
    expect(appt.source).toBe("WHATSAPP");
    expect(store.patients.get("+919876543210")?.name).toBe("Asha");

    const confirmation = wa.sent.find((m) => m.kind === "text" && m.to === patient);
    expect(confirmation && confirmation.kind === "text" && confirmation.body).toContain("Mon 7 Dec, 10:00 AM");

    const alert = wa.sent.find((m) => m.kind === "template");
    expect(alert).toEqual({
      kind: "template",
      to: "919999988888",
      name: DOCTOR_ALERT_TEMPLATE,
      params: ["Asha", "+919876543210", "Mon 7 Dec, 10:00 AM"],
    });
  });

  it("does not double book a taken slot", async () => {
    const { store, wa } = setup();
    await handleIncoming({ from: patient, profileName: "Asha", listReplyId: "slot:2026-12-07T10:00" }, store, wa, now);
    await handleIncoming({ from: "919111122222", profileName: "Ravi", listReplyId: "slot:2026-12-07T10:00" }, store, wa, now);
    expect(store.appointments.get("2026-12-07T10:00")!.patientName).toBe("Asha");
    const msg = wa.last();
    expect(msg.kind === "list" && msg.list.body).toContain("just taken");
  });

  it("keeps an existing patient's saved name", async () => {
    const { store, wa } = setup();
    store.patients.set("+919876543210", { phone: "+919876543210", name: "Asha Kulkarni", source: "MANUAL", createdAt: 0 });
    await handleIncoming({ from: patient, profileName: "A", listReplyId: "slot:2026-12-07T10:15" }, store, wa, now);
    expect(store.appointments.get("2026-12-07T10:15")!.patientName).toBe("Asha Kulkarni");
  });
});

describe("reminders", () => {
  it("sends one template reminder ~24h ahead", async () => {
    const { store, wa } = setup();
    await handleIncoming({ from: patient, profileName: "Asha", listReplyId: "slot:2026-12-07T10:00" }, store, wa, now);
    wa.sent = [];
    const dayBefore = DateTime.fromISO("2026-12-06T10:30", { zone }).toMillis();
    expect(await sendDueReminders(store, wa, dayBefore)).toBe(1);
    expect(wa.sent[0]).toEqual({
      kind: "template",
      to: patient,
      name: REMINDER_TEMPLATE,
      params: ["Asha", "Sunrise Clinic", "Mon 7 Dec", "10:00 AM"],
    });
    expect(await sendDueReminders(store, wa, dayBefore + 15 * 60_000)).toBe(0);
  });
});
