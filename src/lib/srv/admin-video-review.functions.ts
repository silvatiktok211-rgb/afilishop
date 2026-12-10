import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { createClient } from "@supabase/supabase-js";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";
import type { Database } from "@/integrations/supabase/types";

const decisionSchema = z.object({
  jobId: z.string().uuid(),
  decision: z.enum(["approved", "rejected", "needs_more_info"]),
  aiOriginAssessment: z.enum(["suspected_ai", "no_indication", "unknown"]),
  reason: z.string().trim().min(3).max(500),
});

async function requireAdmin(context: any) {
  const { userId, supabase } = context;
  if (!userId) throw new Error("Faça login novamente.");
  // user_roles is the source of truth; never trust client-supplied isAdmin.
  const { data, error } = await supabase.from("user_roles")
    .select("role").eq("user_id", userId).eq("role", "admin").maybeSingle();
  if (error || data?.role !== "admin") throw new Error("Acesso restrito a administradores.");
  const { data: account, error: accountError } = await supabase.from("profiles")
    .select("status,is_banned").eq("id", userId).maybeSingle();
  if (accountError || !account || account.is_banned || account.status !== "active")
    throw new Error("Conta administrativa inativa ou indisponível.");
}

function serviceClient() {
  const url = process.env.SUPABASE_URL;
  const key = process.env.SUPABASE_SERVICE_ROLE_KEY;
  if (!url || !key) throw new Error("Serviço de revisão indisponível.");
  // Service role is strictly server-side, never returned to a browser.
  return createClient<Database>(url, key, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

type Candidate = {
  labels?: string[];
  needsReview?: boolean;
  suggestTemporaryHide?: boolean;
  frameObservations?: Array<{ frame: number; category: string; syntheticSuspicion: boolean | null }>;
};
export type AdminVideoReviewRow = {
  id: string;
  videoId: string;
  videoUrl: string | null;
  thumbnailUrl: string | null;
  ownerName: string;
  ownerId: string;
  description: string;
  createdAt: string;
  status: string;
  candidate: Candidate | null;
  isActive: boolean;
  moderationDisabled: boolean;
  decision: "approved" | "rejected" | "needs_more_info" | null;
  reviewedAt: string | null;
  aiOriginAssessment: "suspected_ai" | "no_indication" | "unknown" | null;
  reviewerReason: string | null;
};

/** Advisory review queue; read-only. Never returns private secrets or raw inference frames. */
export const getAdminVideoReviewQueue = createServerFn({ method: "GET" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    await requireAdmin(context);
    const admin = serviceClient();
    const { data: jobs, error: jobError } = await admin
      .from("secondary_ai_review_jobs")
      .select("id,video_id,status,candidate,created_at,updated_at")
      .in("status", ["candidate", "pending", "processing", "manual_review"])
      .order("updated_at", { ascending: false })
      .limit(100);
    if (jobError) throw new Error("Não foi possível carregar a fila de revisão.");

    const ids = Array.from(new Set((jobs ?? []).map(j => j.video_id)));
    if (!ids.length) return { rows: [] as AdminVideoReviewRow[], decisionsReady: true, truncated: false };

    const { data: videos, error: videosError } = await admin.from("social_videos")
      .select("id,user_id,description,thumbnail_url,video_url,is_active,moderation_disabled")
      .in("id", ids);
    if (videosError) throw new Error("Não foi possível consultar os vídeos.");

    const owners = Array.from(new Set((videos ?? []).map(v => v.user_id)));
    const { data: profiles, error: profilesError } = owners.length
      ? await admin.from("profiles").select("id,display_name").in("id", owners)
      : { data: [], error: null };
    if (profilesError) throw new Error("Não foi possível consultar os autores.");

    // A new migration enables persisted human decisions. Until it is applied,
    // videos can still be inspected, but action buttons remain disabled.
    const { data: reviews, error: reviewError } = await (admin as any)
      .from("admin_video_review_decisions")
      .select("job_id,decision,ai_origin_assessment,reviewed_at,reason")
      .in("job_id", (jobs ?? []).map(j => j.id));
    if (reviewError && !["42P01", "PGRST205"].includes(reviewError.code ?? "")) {
      throw new Error("Não foi possível consultar as decisões anteriores.");
    }
    const decisionsReady = !reviewError;
    const byVideo = new Map((videos ?? []).map(v => [v.id, v]));
    const names = new Map((profiles ?? []).map(p => [p.id, p.display_name]));
    const byJob = new Map(((reviews ?? []) as any[]).map(r => [r.job_id, r]));

    const rows: AdminVideoReviewRow[] = (jobs ?? []).map(j => {
      const v = byVideo.get(j.video_id);
      const review = byJob.get(j.id);
      return {
        id: j.id,
        videoId: j.video_id,
        videoUrl: v?.video_url ?? null,
        thumbnailUrl: v?.thumbnail_url ?? null,
        ownerName: names.get(v?.user_id ?? "") || "Usuário",
        ownerId: v?.user_id ?? "",
        description: v?.description || "",
        createdAt: j.created_at,
        status: j.status,
        candidate: j.candidate as Candidate | null,
        isActive: v?.is_active === true,
        moderationDisabled: v?.moderation_disabled === true,
        decision: review?.decision ?? null,
        reviewedAt: review?.reviewed_at ?? null,
        aiOriginAssessment: review?.ai_origin_assessment ?? null,
        reviewerReason: review?.reason ?? null,
      };
    });
    return { rows, decisionsReady, truncated: (jobs ?? []).length === 100 };
  });

export const decideAdminVideoReview = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((input: unknown) => decisionSchema.parse(input))
  .handler(async ({ context, data }) => {
    await requireAdmin(context);
    // Execute as the authenticated admin, NOT as service-role. The DB checks
    // auth.uid(), validates candidate state and atomically records audit/enforcement.
    const { data: result, error } = await (context.supabase as any)
      .rpc("admin_decide_secondary_video", {
        _job_id: data.jobId,
        _decision: data.decision,
        _ai_origin_assessment: data.aiOriginAssessment,
        _reason: data.reason,
      });
    if (error) {
      if (error.code === "PGRST202" || error.code === "42883")
        throw new Error("A revisão administrativa ainda não foi instalada no banco.");
      throw new Error(error.message || "Não foi possível registrar a decisão.");
    }
    return { ok: result === true };
  });
