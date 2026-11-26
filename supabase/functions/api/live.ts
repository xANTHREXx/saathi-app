/** Live-location shares: open while an alert is active, gone after an hour without an update. */
export const LIVE_TTL_MS = 60 * 60 * 1000;

/** A contact who tapped "I'm on it" on the live page: the name they gave, and when (epoch seconds). */
export interface Ack { name: string; at: number }

export interface LiveShare {
  token: string; name: string; plate: string | null;
  last: { lat: number; lng: number; t: number } | null;
  events: string[]; touched: number;
  /** Who said they're on it. Her phone stops the follow-up texts once there is one. */
  acks: Ack[];
}

const MAX_ACKS = 5;

export const newShare = (token: string, body: Record<string, unknown>, now: number): LiveShare => ({
  token,
  name: String(body.name || "She").slice(0, 40),
  plate: body.plate ? String(body.plate).slice(0, 16) : null,
  last: null,
  events: [],
  touched: now,
  acks: [],
});

/**
 * "I'm on it" from someone with the link. The name is whatever they typed, cut short; the same name twice counts
 * once, and only the first few are kept. It doesn't count as her update, so it can't keep an old link alive.
 */
export function addAck(s: LiveShare, body: Record<string, unknown>, now: number): LiveShare {
  const name = String(body.name ?? "").replace(/[\u0000-\u001f<>]/g, "").trim().slice(0, 30) || "Someone";
  if (s.acks.some((a) => a.name.toLowerCase() === name.toLowerCase()) || s.acks.length >= MAX_ACKS) return s;
  return { ...s, acks: [...s.acks, { name, at: Math.floor(now / 1000) }] };
}

export function applyUpdate(s: LiveShare, body: Record<string, unknown>, now: number): LiveShare | null {
  const lat = Number(body.lat), lng = Number(body.lng), t = Number(body.t);
  if (!Number.isFinite(lat) || !Number.isFinite(lng)) return null;
  return {
    ...s,
    last: { lat, lng, t: Number.isFinite(t) ? t : Math.floor(now / 1000) },
    events: Array.isArray(body.events) ? body.events.slice(-10).map((e) => String(e).slice(0, 120)) : s.events,
    touched: now,
  };
}

export const isLive = (s: LiveShare | null, now: number): s is LiveShare => !!s && now - s.touched <= LIVE_TTL_MS;
export const publicState = (s: LiveShare) => ({ name: s.name, plate: s.plate, last: s.last, events: s.events, acks: s.acks });
export const validToken = (t: string) => /^[0-9a-f]{32}$/.test(t);
