import { doc, getDoc } from 'firebase/firestore';
import { db } from './firebase';

export interface ResolvedIceConfig {
  iceServers: RTCIceServer[];
  hasTurnRelay: boolean;
  forceRelay: boolean;
}

const DEFAULT_STUN_SERVERS: RTCIceServer[] = [
  { urls: 'stun:stun.l.google.com:19302' },
  { urls: 'stun:stun1.l.google.com:19302' },
  { urls: 'stun:stun2.l.google.com:19302' },
  { urls: 'stun:stun3.l.google.com:19302' },
  { urls: 'stun:stun4.l.google.com:19302' },
  { urls: 'stun:stun.cloudflare.com:3478' },
  { urls: 'stun:stunserver2025.stunprotocol.org:3478' }
];

const CACHE_TTL_MS = 5 * 60 * 1000;
let cachedConfig: ResolvedIceConfig | null = null;
let cachedAtMs = 0;

export function invalidateIceCache(): void {
  cachedConfig = null;
  cachedAtMs = 0;
}

function isTurnUrl(urls: string | string[]): boolean {
  const list = Array.isArray(urls) ? urls : [urls];
  return list.some((u) => /^turns?:/i.test(u.trim()));
}

async function fetchMeteredCredentials(domain: string, apiKey: string): Promise<RTCIceServer[]> {
  const cleanDomain = domain
    .trim()
    .replace(/^https?:\/\//i, '')
    .replace(/\/+$/, '');
  const cleanKey = apiKey.trim();
  if (!cleanDomain || !cleanKey) return [];

  const controller = new AbortController();
  const timer = window.setTimeout(() => controller.abort(), 1800);
  try {
    const res = await fetch(
      `https://${cleanDomain}/api/v1/turn/credential?apiKey=${encodeURIComponent(cleanKey)}`,
      { signal: controller.signal }
    );
    if (!res.ok) return [];
    const data = await res.json();
    if (!Array.isArray(data)) return [];
    return data.filter((item): item is RTCIceServer => Boolean(item && item.urls));
  } catch {
    return [];
  } finally {
    window.clearTimeout(timer);
  }
}

export async function resolveIceServers(): Promise<ResolvedIceConfig> {
  const now = Date.now();
  if (cachedConfig && now - cachedAtMs < CACHE_TTL_MS) {
    return cachedConfig;
  }

  const servers: RTCIceServer[] = [...DEFAULT_STUN_SERVERS];
  let hasTurnRelay = false;
  let forceRelay = false;

  try {
    const snapPromise = getDoc(doc(db, 'appConfig', 'rtcConfig'));
    const timeoutPromise = new Promise<null>((resolve) =>
      window.setTimeout(() => resolve(null), 1800)
    );
    const snap = await Promise.race([snapPromise, timeoutPromise]);
    const data = snap && snap.exists() ? snap.data() : null;

    if (data) {
      forceRelay = Boolean(data.forceRelay);
      const domain = String(data.meteredDomain || '');
      const apiKey = String(data.meteredApiKey || '');
      if (domain.trim() && apiKey.trim()) {
        const metered = await fetchMeteredCredentials(domain, apiKey);
        for (const s of metered) {
          servers.push(s);
          if (isTurnUrl(s.urls)) hasTurnRelay = true;
        }
      }

      const rawUrls = String(data.turnUrls || '')
        .split(/[\n,;]+/)
        .map((u) => u.trim())
        .filter(Boolean);
      const username = String(data.turnUsername || '').trim();
      const credential = String(data.turnCredential || '').trim();

      for (const raw of rawUrls) {
        const normalized = /^(stun|turns?):/i.test(raw) ? raw : `turn:${raw}`;
        const entry: RTCIceServer = { urls: normalized };
        if (username) entry.username = username;
        if (credential) entry.credential = credential;
        servers.push(entry);
        if (isTurnUrl(normalized)) hasTurnRelay = true;
      }
    }
  } catch {
    // Fallback to STUN servers
  }

  // Optional build-time Vite env overrides if set
  const envDomain = String(import.meta.env.VITE_METERED_TURN_DOMAIN || '').trim();
  const envKey = String(import.meta.env.VITE_METERED_TURN_API_KEY || '').trim();
  if (!hasTurnRelay && envDomain && envKey) {
    const metered = await fetchMeteredCredentials(envDomain, envKey);
    for (const s of metered) {
      servers.push(s);
      if (isTurnUrl(s.urls)) hasTurnRelay = true;
    }
  }

  const envUrls = String(import.meta.env.VITE_TURN_URLS || '')
    .split(/[\n,;]+/)
    .map((u) => u.trim())
    .filter(Boolean);
  const envUser = String(import.meta.env.VITE_TURN_USERNAME || '').trim();
  const envCred = String(import.meta.env.VITE_TURN_CREDENTIAL || '').trim();
  for (const raw of envUrls) {
    const normalized = /^(stun|turns?):/i.test(raw) ? raw : `turn:${raw}`;
    const entry: RTCIceServer = { urls: normalized };
    if (envUser) entry.username = envUser;
    if (envCred) entry.credential = envCred;
    servers.push(entry);
    if (isTurnUrl(normalized)) hasTurnRelay = true;
  }

  const resolved: ResolvedIceConfig = {
    iceServers: servers,
    hasTurnRelay,
    forceRelay: forceRelay && hasTurnRelay
  };
  cachedConfig = resolved;
  cachedAtMs = Date.now();
  return resolved;
}
