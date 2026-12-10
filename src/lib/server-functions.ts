/**
 * Server Functions Bridge
 * 
 * This file re-exports server functions from src/server/* in a way that bypasses
 * Vite's import protection. Client components can import from this file instead of
 * directly from src/server/*, which is blocked by the Vite plugin.
 * 
 * The actual functions are still createServerFn() instances, so they work via RPC.
 */

export { extractProductFromUrl } from "@/lib/srv/extract.functions";
export { fetchMLProduct } from "@/lib/srv/ml.functions";
export {
  mlGetStatus,
  mlExchangeCode,
  mlRefreshNow,
  mlDisconnect,
} from "@/lib/srv/ml-oauth.functions";
export { saveMLProduct, listMyMLProducts, backfillMLProducts, getMLProductDetail } from "@/lib/srv/ml.functions";
export { awardPoints } from "@/lib/srv/points.functions";
export {
  getMyEntitlements,
  consumeFeature,
  activateSubscriptionPlan,
  boostProduct,
} from "@/lib/srv/entitlements.functions";
export { trackProductView } from "@/lib/srv/tracking.functions";
export { getMLEnrichment } from "@/lib/srv/ml.functions";
export { addComment, listComments, promoteComment, deleteComment } from "@/lib/srv/comments.functions";
export { saveAiKeys, getAiKeys, extractWithAI, aiStrategyChat } from "@/lib/srv/ai.functions";
export { sendAdminNotification } from "@/lib/srv/admin-notification-dispatch.functions";
export {
  setUserRole,
  listUsersWithRoles,
  setUserVerification,
  setUserStatus,
  setUserLivePermission,
  deleteNotification,
  deleteGlobalNotification,
} from "@/lib/srv/notifications.functions";
export {
  markPremiumTutorialDone,
  requestExtraSlots,
  getPremiumSettings,
} from "@/lib/srv/premium.functions";

// VIP rebuilt engine: one source of truth for search, selection, detail,
// affiliate validation, publication and deletion. The old V2/V3/V4/V5
// cascade is intentionally bypassed here.
export {
  assistantGetUsage,
  assistantSearch,
  assistantSelectProduct,
  assistantFetchProductDetail,
  assistantValidateAffiliate,
  assistantPublish,
  deleteMLProduct,
} from "@/lib/srv/vip-engine.functions";

// Debug/history remains available from the legacy module for admin tooling only.
export { assistantGetSearchDebug } from "@/lib/srv/assistant.functions";
export { assistantChat } from "@/lib/srv/assistant-chat-ux.functions";

export {
  runSeoAgent,
  runTrendsAgent,
  runModerationAgent,
  runRecommendationsAgent,
  listAiSuggestions,
  reviewAiSuggestion,
} from "@/lib/srv/ai-director.functions";
export {
  mlSearchByNameOrLink,
  mlTestMultipleCategories,
  getExampleMlbProducts,
  getTestCategories,
} from "@/lib/srv/assistant-ml-link-search.functions";
\nexport { getAdminVideoReviewQueue, decideAdminVideoReview } from "@/lib/srv/admin-video-review.functions";\nexport type { AdminVideoReviewRow } from "@/lib/srv/admin-video-review.functions";\n