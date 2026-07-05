import { defineTool } from "@lovable.dev/mcp-js";
import { createClient } from "@supabase/supabase-js";
import { z } from "zod";

function publicClient() {
  return createClient(process.env.SUPABASE_URL!, process.env.SUPABASE_PUBLISHABLE_KEY!, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

export default defineTool({
  name: "search_products",
  title: "Search products",
  description:
    "Search AfiliShop's catalog of affiliate products by keyword. Returns matching products with title, price, discount, and link.",
  inputSchema: {
    query: z.string().trim().min(1).describe("Search term matched against product title/description."),
    limit: z.number().int().min(1).max(50).optional().describe("Max results (default 12)."),
  },
  annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false },
  handler: async ({ query, limit }) => {
    const supabase = publicClient();
    const { data, error } = await supabase
      .from("products")
      .select("id,title,price,old_price,discount_percentage,currency,image_url,affiliate_url,free_shipping")
      .or(`title.ilike.%${query}%,description.ilike.%${query}%`)
      .order("priority_tier", { ascending: false })
      .limit(limit ?? 12);

    if (error) {
      return { content: [{ type: "text", text: `Error: ${error.message}` }], isError: true };
    }
    return {
      content: [{ type: "text", text: JSON.stringify(data ?? []) }],
      structuredContent: { products: data ?? [] },
    };
  },
});
