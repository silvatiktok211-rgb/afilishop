import { defineTool } from "@lovable.dev/mcp-js";
import { createClient } from "@supabase/supabase-js";
import { z } from "zod";

function publicClient() {
  return createClient(process.env.SUPABASE_URL!, process.env.SUPABASE_PUBLISHABLE_KEY!, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

export default defineTool({
  name: "list_products_by_category",
  title: "List products by category",
  description: "List AfiliShop products in a given category (by slug), sorted by priority.",
  inputSchema: {
    slug: z.string().trim().min(1).describe("Category slug from list_categories."),
    limit: z.number().int().min(1).max(50).optional().describe("Max results (default 20)."),
  },
  annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false },
  handler: async ({ slug, limit }) => {
    const supabase = publicClient();
    const { data: cat, error: catErr } = await supabase
      .from("categories")
      .select("id")
      .eq("slug", slug)
      .maybeSingle();
    if (catErr) return { content: [{ type: "text", text: `Error: ${catErr.message}` }], isError: true };
    if (!cat) return { content: [{ type: "text", text: "Category not found" }], isError: true };

    const { data, error } = await supabase
      .from("products")
      .select("id,title,price,old_price,discount_percentage,currency,image_url,affiliate_url,free_shipping")
      .eq("category_id", cat.id)
      .order("priority_tier", { ascending: false })
      .limit(limit ?? 20);

    if (error) return { content: [{ type: "text", text: `Error: ${error.message}` }], isError: true };
    return {
      content: [{ type: "text", text: JSON.stringify(data ?? []) }],
      structuredContent: { products: data ?? [] },
    };
  },
});
