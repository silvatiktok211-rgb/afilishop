import { createFileRoute } from "@tanstack/react-router";
import type {} from "@tanstack/react-start";
import { createClient } from "@supabase/supabase-js";

const BASE_URL = "https://afilishop.lovable.app";

interface SitemapEntry {
  path: string;
  lastmod?: string;
  changefreq?: "always" | "hourly" | "daily" | "weekly" | "monthly" | "yearly" | "never";
  priority?: string;
}

export const Route = createFileRoute("/sitemap.xml")({
  server: {
    handlers: {
      GET: async () => {
        const entries: SitemapEntry[] = [
          { path: "/", changefreq: "daily", priority: "1.0" },
          { path: "/busca", changefreq: "weekly", priority: "0.5" },
          { path: "/planos", changefreq: "monthly", priority: "0.6" },
          { path: "/videos", changefreq: "daily", priority: "0.6" },
          { path: "/lives", changefreq: "daily", priority: "0.5" },
          { path: "/ranking", changefreq: "weekly", priority: "0.4" },
          { path: "/seja-vendedor", changefreq: "monthly", priority: "0.5" },
          { path: "/termos", changefreq: "yearly", priority: "0.2" },
          { path: "/privacidade", changefreq: "yearly", priority: "0.3" },
          { path: "/excluir-conta", changefreq: "yearly", priority: "0.2" },
          { path: "/login", changefreq: "yearly", priority: "0.3" },
          { path: "/cadastro", changefreq: "yearly", priority: "0.3" },
        ];

        try {
          const url = process.env.SUPABASE_URL || process.env.VITE_SUPABASE_URL;
          const key = process.env.SUPABASE_PUBLISHABLE_KEY || process.env.VITE_SUPABASE_PUBLISHABLE_KEY;
          if (url && key) {
            const sb = createClient(url, key, { auth: { persistSession: false } });
            const [{ data: cats }, { data: prods }, { data: stores }] = await Promise.all([
              sb.from("categories").select("slug"),
              sb.from("products").select("id,updated_at").limit(1000),
              sb.from("stores").select("slug").limit(500),
            ]);
            (cats || []).forEach((c: any) => c?.slug && entries.push({ path: `/categoria/${c.slug}`, changefreq: "weekly", priority: "0.7" }));
            (prods || []).forEach((p: any) => p?.id && entries.push({ path: `/produto/${p.id}`, lastmod: p.updated_at?.slice(0, 10), changefreq: "weekly", priority: "0.8" }));
            (stores || []).forEach((s: any) => s?.slug && entries.push({ path: `/loja/${s.slug}`, changefreq: "weekly", priority: "0.6" }));
          }
        } catch (e) {
          console.warn("sitemap: dynamic entries failed", e);
        }

        const urls = entries.map((e) =>
          [
            `  <url>`,
            `    <loc>${BASE_URL}${e.path}</loc>`,
            e.lastmod ? `    <lastmod>${e.lastmod}</lastmod>` : null,
            e.changefreq ? `    <changefreq>${e.changefreq}</changefreq>` : null,
            e.priority ? `    <priority>${e.priority}</priority>` : null,
            `  </url>`,
          ].filter(Boolean).join("\n"),
        );

        const xml = [
          `<?xml version="1.0" encoding="UTF-8"?>`,
          `<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">`,
          ...urls,
          `</urlset>`,
        ].join("\n");

        return new Response(xml, {
          headers: {
            "Content-Type": "application/xml",
            "Cache-Control": "public, max-age=3600",
          },
        });
      },
    },
  },
});
