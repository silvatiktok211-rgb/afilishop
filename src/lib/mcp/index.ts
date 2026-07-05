import { defineMcp } from "@lovable.dev/mcp-js";
import searchProducts from "./tools/search-products";
import getProduct from "./tools/get-product";
import listCategories from "./tools/list-categories";
import listProductsByCategory from "./tools/list-products-by-category";

export default defineMcp({
  name: "afilishop-mcp",
  title: "AfiliShop",
  version: "0.1.0",
  instructions:
    "Tools for AfiliShop, a marketplace of curated affiliate deals. Use search_products or list_products_by_category to discover offers, list_categories to browse the catalog, and get_product for full details including the affiliate purchase link.",
  tools: [searchProducts, getProduct, listCategories, listProductsByCategory],
});
