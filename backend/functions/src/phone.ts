/** WhatsApp sends numbers as digits with country code ("919876543210"); the app stores "+919876543210". */
export function waIdToPhone(waId: string): string {
  return "+" + waId.replace(/\D/g, "");
}

export function phoneToWaId(phone: string): string {
  return phone.replace(/\D/g, "");
}
