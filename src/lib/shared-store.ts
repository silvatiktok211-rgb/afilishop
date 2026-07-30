import { useCallback, useEffect, useRef, useState } from "react";

/**
 * Tiny shared client-side cache.
 *
 * Motivation: hooks like useFavorites / usePoints / useSettings were called
 * inside list items (ProductCard, BuyButton), so a page with 20 cards fired 20
 * identical requests. This store dedupes in-flight requests, caches the result
 * for a TTL and broadcasts updates to every subscriber, so N components share
 * exactly one network call.
 */

type Entry = {
  data: unknown;
  ts: number;
  inflight?: Promise<unknown>;
  subs: Set<(data: unknown) => void>;
};

const cache = new Map<string, Entry>();

function entryFor(key: string): Entry {
  let e = cache.get(key);
  if (!e) {
    e = { data: undefined, ts: 0, subs: new Set() };
    cache.set(key, e);
  }
  return e;
}

export function getShared<T>(key: string): T | undefined {
  return cache.get(key)?.data as T | undefined;
}

export function setShared<T>(key: string, data: T) {
  const e = entryFor(key);
  e.data = data;
  e.ts = Date.now();
  e.subs.forEach((fn) => fn(data));
}

export function invalidateShared(key: string) {
  const e = cache.get(key);
  if (e) e.ts = 0;
}

export async function loadShared<T>(
  key: string,
  fetcher: () => Promise<T>,
  ttl: number,
  force = false,
): Promise<T> {
  const e = entryFor(key);
  if (!force && e.ts > 0 && Date.now() - e.ts < ttl) return e.data as T;
  if (e.inflight) return e.inflight as Promise<T>;

  const p = fetcher()
    .then((data) => {
      e.inflight = undefined;
      setShared(key, data);
      return data;
    })
    .catch((err) => {
      e.inflight = undefined;
      throw err;
    });

  e.inflight = p as Promise<unknown>;
  return p;
}

export function useSharedResource<T>(
  key: string | null,
  fetcher: () => Promise<T>,
  options: { ttl?: number; fallback: T },
) {
  const { ttl = 60_000, fallback } = options;
  const fetcherRef = useRef(fetcher);
  fetcherRef.current = fetcher;

  const [data, setData] = useState<T>(() => (key ? (getShared<T>(key) ?? fallback) : fallback));
  const [loading, setLoading] = useState(() => (key ? getShared<T>(key) === undefined : false));

  useEffect(() => {
    if (!key) {
      setData(fallback);
      setLoading(false);
      return;
    }
    let alive = true;
    const e = entryFor(key);
    const sub = (d: unknown) => {
      if (alive) setData(d as T);
    };
    e.subs.add(sub);
    if (e.data !== undefined) setData(e.data as T);

    void loadShared<T>(key, () => fetcherRef.current(), ttl)
      .catch((err) => console.error(`useSharedResource(${key}):`, err))
      .finally(() => {
        if (alive) setLoading(false);
      });

    return () => {
      alive = false;
      e.subs.delete(sub);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key, ttl]);

  const refresh = useCallback(async () => {
    if (!key) return;
    try {
      await loadShared<T>(key, () => fetcherRef.current(), ttl, true);
    } catch (err) {
      console.error(`useSharedResource(${key}) refresh:`, err);
    }
  }, [key, ttl]);

  return { data, loading, refresh, setData: (d: T) => key && setShared(key, d) };
}
