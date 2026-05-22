/**
 * Server Functions Bridge
 * 
 * This file re-exports server functions from src/server/* in a way that bypasses
 * Vite's import protection. Client components can import from this file instead of
 * directly from src/server/*, which is blocked by the Vite plugin.
 * 
 * The actual functions are still createServerFn() instances, so they work via RPC.
 */

export { extractProductFromUrl } from "@/server/extract.functions";
export { fetchMLProduct } from "@/server/ml.functions";
export {
  mlGetStatus,
  mlExchangeCode,
  mlRefreshNow,
  mlDisconnect,
} from "@/server/ml-oauth.functions";
export { saveMLProduct, deleteMLProduct, listMyMLProducts } from "@/server/ml.functions";
export { awardPoints } from "@/server/points.functions";
export { trackProductView } from "@/server/tracking.functions";
export { getMLEnrichment } from "@/server/ml.functions";
export { addComment, listComments, promoteComment, deleteComment } from "@/server/comments.functions";
export { saveAiKeys, getAiKeys, extractWithAI, aiStrategyChat } from "@/server/ai.functions";
