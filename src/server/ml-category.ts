// Server-only helper: map ML category to local category id.
// Imported only by ml.functions.ts inside its .handler().

import type { SupabaseClient } from "@supabase/supabase-js";

function norm(s: string): string {
  return (s || "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .trim();
}

export async function mapMLCategoryToLocal(
  admin: SupabaseClient,
  pathNames: string[],
): Promise<string | null> {
  if (!pathNames?.length) return null;
  const { data: cats } = await admin.from("categories").select("id,name,slug");
  if (!cats?.length) return null;

  const idx = new Map<string, string>();
  for (const c of cats as any[]) {
    idx.set(norm(c.name), c.id);
    if (c.slug) idx.set(norm(c.slug), c.id);
  }

  // Try leaf first, walk up the path
  for (let i = pathNames.length - 1; i >= 0; i--) {
    const key = norm(pathNames[i]);
    if (idx.has(key)) return idx.get(key)!;
    // partial contains
    for (const [k, v] of idx) {
      if (k.length > 2 && (k.includes(key) || key.includes(k))) return v;
    }
  }
  return null;
}
