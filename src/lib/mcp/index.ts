import { auth, defineMcp } from "@lovable.dev/mcp-js";
import searchProducts from "./tools/search-products";
import getProduct from "./tools/get-product";
import listCategories from "./tools/list-categories";
import listProductsByCategory from "./tools/list-products-by-category";

const projectRef = import.meta.env.VITE_SUPABASE_PROJECT_ID ?? "project-ref-unset";

export default defineMcp({
  name: "afilishop-mcp",
  title: "AfiliShop",
  version: "0.1.0",
  instructions:
    "Tools for AfiliShop, a marketplace of curated affiliate deals. Use search_products or list_products_by_category to discover offers, list_categories to browse the catalog, and get_product for full details including the affiliate purchase link.",
  auth: auth.oauth.issuer({
    issuer: `https://${projectRef}.supabase.co/auth/v1`,
    acceptedAudiences: "authenticated",
  }),
  tools: [searchProducts, getProduct, listCategories, listProductsByCategory],
});

