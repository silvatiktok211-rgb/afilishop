/**
 * Server Functions Bridge
 * 
 * This file re-exports server functions from src/server/* in a way that bypasses
 * Vite's import protection. Client components can import from this file instead of
 * directly from src/server/*, which is blocked by the Vite plugin.
 * 
 * The actual functions are still createServerFn() instances, so they work via RPC.
 */

export { extractProductFromUrl } from "@/lib/server/extract.functions";
export { fetchMLProduct } from "@/lib/server/ml.functions";
export {
  mlGetStatus,
  mlExchangeCode,
  mlRefreshNow,
  mlDisconnect,
} from "@/lib/server/ml-oauth.functions";
export { saveMLProduct, deleteMLProduct, listMyMLProducts, backfillMLProducts } from "@/lib/server/ml.functions";
export { awardPoints } from "@/lib/server/points.functions";
export { trackProductView } from "@/lib/server/tracking.functions";
export { getMLEnrichment } from "@/lib/server/ml.functions";
export { addComment, listComments, promoteComment, deleteComment } from "@/lib/server/comments.functions";
export { saveAiKeys, getAiKeys, extractWithAI, aiStrategyChat } from "@/lib/server/ai.functions";
export {
  sendAdminNotification,
  setUserRole,
  listUsersWithRoles,
  setUserVerification,
  setUserStatus,
  deleteNotification,
  deleteGlobalNotification,
} from "@/lib/server/notifications.functions";
