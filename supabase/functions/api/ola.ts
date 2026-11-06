/**
 * Routes and address search from Ola Maps (free monthly allowance, no card). Its results may sit on another map when
 * they're credited, so app versions that show "Ola Maps" by the route and the search box call these. Older versions
 * (0.3 and before) don't credit it and stay on route.ts and places.ts.
 * Before real users: Ola's terms (section 6(a) VII, XV, XVII) appear to bar a safety app without its written OK.
 * What she types and where a trip goes reach Ola through this server; nothing is stored here.
 */
import type { PlaceHit } from "./places.ts";
import { NO_ROUTE, type LatLng, type Route } from "./route.ts";

const BASE = "https://api.olamaps.io";
const MAX_POINTS = 800;
const SUGGESTIONS = 5;

/** Ola routes autos and bike taxis on their own networks, unlike OpenRouteService. Bus and train get no route. */
export function olaModeFor(mode: unknown): string | null {
  switch (String(mode || "").toUpperCase()) {
    case "WALK": return "walking";
    case "AUTO": return "auto";
    case "CAB": return "driving";
    case "BIKE": return "bike";
    default: return null;
  }
}

/**
 * Ola's overview polyline in the usual encoding. Its docs don't give the precision, so take whichever of five or
 * six decimal places puts the start nearest where the trip starts.
 */
export function decodePolyline(encoded: string, start: LatLng): LatLng[] {
  const raw: [number, number][] = [];
  let i = 0, lat = 0, lng = 0;
  const next = () => {
    let shift = 0, result = 0, b: number;
    do {
      b = encoded.charCodeAt(i++) - 63;
      result |= (b & 0x1f) << shift;
      shift += 5;
    } while (b >= 0x20 && i < encoded.length);
    return result & 1 ? ~(result >> 1) : result >> 1;
  };
  while (i < encoded.length) {
    lat += next();
    lng += next();
    raw.push([lat, lng]);
  }
  if (!raw.length) return [];
  const off = (scale: number) => Math.abs(raw[0][0] / scale - start.lat) + Math.abs(raw[0][1] / scale - start.lng);
  const scale = off(1e5) <= off(1e6) ? 1e5 : 1e6;
  return raw.map(([a, b]) => ({ lat: a / scale, lng: b / scale }));
}

const valid = (p: unknown): p is LatLng =>
  !!p && Number.isFinite((p as LatLng).lat) && Number.isFinite((p as LatLng).lng);
const at = (p: LatLng) => `${p.lat},${p.lng}`;
const traced = () => ({ "X-Request-Id": crypto.randomUUID() });

export async function olaRoute(body: Record<string, unknown>, key: string | undefined, fetcher: typeof fetch = fetch): Promise<Route> {
  const { from, to, mode } = body;
  const olaMode = olaModeFor(mode);
  if (!key || !olaMode || !valid(from) || !valid(to)) return NO_ROUTE;
  try {
    const q = new URLSearchParams({
      origin: at(from), destination: at(to), mode: olaMode,
      alternatives: "false", steps: "false", overview: "full", api_key: key,
    });
    // The key travels in the URL, so failures log the status and body only.
    const r = await fetcher(`${BASE}/routing/v1/directions?${q}`, {
      method: "POST", headers: traced(), signal: AbortSignal.timeout(10_000),
    });
    if (!r.ok) {
      console.warn(`route failed: Ola Maps ${r.status} ${(await r.text()).slice(0, 200)}`);
      return NO_ROUTE;
    }
    const first = (await r.json())?.routes?.[0];
    const line = first?.overview_polyline;
    const encoded = typeof line === "string" ? line : line?.points;
    if (typeof encoded !== "string" || !encoded) return NO_ROUTE;
    const all = decodePolyline(encoded, from);
    const step = Math.ceil(all.length / MAX_POINTS);
    const points = all.filter((_, i) => i % step === 0 || i === all.length - 1);
    const legs: unknown[] = Array.isArray(first?.legs) ? first.legs : [];
    const secs = legs.reduce<number>((sum, l) => sum + Number((l as { duration?: unknown })?.duration), 0);
    return { points, duration_s: legs.length && Number.isFinite(secs) ? Math.round(secs) : null };
  } catch (e) {
    console.warn("route failed:", String(e));
    return NO_ROUTE;
  }
}

export async function olaPlaces(
  q: string,
  near: LatLng | null,
  key: string | undefined,
  fetcher: typeof fetch = fetch,
): Promise<PlaceHit[]> {
  const input = q.trim().slice(0, 100);
  if (!key || input.length < 3) return [];
  try {
    const params = new URLSearchParams({ input, api_key: key });
    if (near) params.set("location", at(near));
    const r = await fetcher(`${BASE}/places/v1/autocomplete?${params}`, { headers: traced(), signal: AbortSignal.timeout(6_000) });
    if (!r.ok) {
      console.warn(`places failed: Ola Maps ${r.status} ${(await r.text()).slice(0, 200)}`);
      return [];
    }
    const out: PlaceHit[] = [];
    for (const p of ((await r.json())?.predictions ?? []) as Record<string, any>[]) {
      const f = p?.structured_formatting ?? {};
      const label = typeof f.main_text === "string" && f.main_text ? f.main_text : typeof p?.description === "string" ? p.description : "";
      const lat = Number(p?.geometry?.location?.lat), lng = Number(p?.geometry?.location?.lng);
      if (!label || !Number.isFinite(lat) || !Number.isFinite(lng)) continue;
      out.push({ label, sub: typeof f.secondary_text === "string" ? f.secondary_text : "", lat, lng });
    }
    return out.slice(0, SUGGESTIONS);
  } catch (e) {
    console.warn("places failed:", String(e));
    return [];
  }
}
