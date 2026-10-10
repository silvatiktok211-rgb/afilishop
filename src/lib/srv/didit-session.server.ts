const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export function validateDiditSession(value: unknown, userId: string, workflowId: string) {
  if (!value || typeof value !== "object" || Array.isArray(value)) return null;
  const data = value as Record<string, unknown>;
  if (
    typeof data.session_id !== "string" || !UUID_RE.test(data.session_id) ||
    typeof data.session_token !== "string" || !data.session_token.trim() ||
    // The documented legacy KYC response omits session_kind. Reject any
    // explicitly different kind; session_id must still be a KYC UUID.
    (data.session_kind !== undefined && data.session_kind !== "user") ||
    (data.vendor_data !== undefined && data.vendor_data !== userId) ||
    (data.workflow_id !== undefined && data.workflow_id !== workflowId)
  ) return null;
  return {
    sessionId: data.session_id,
    sessionToken: data.session_token,
    status: typeof data.status === "string" ? data.status : "Not Started",
    environment: typeof data.environment === "string" ? data.environment : null,
    verificationUrl: safeVerificationUrl(data.url ?? data.verification_url ?? data.session_url),
  };
}

function safeVerificationUrl(value: unknown): string | null {
  if (typeof value !== "string") return null;
  try {
    const url = new URL(value);
    return url.protocol === "https:" && url.hostname.endsWith(".didit.me")
      && !url.username && !url.password ? url.href : null;
  } catch { return null; }
}

type DatabaseError = { code?: string };
type SessionRow = {
  session_id: string;
  user_id: string;
  workflow_id: string;
  status: string;
  environment: string | null;
  updated_at: string;
};
type SessionTable = {
  insert(row: SessionRow): PromiseLike<{ error: DatabaseError | null }>;
  select(columns: string): {
    eq(column: string, value: string): {
      maybeSingle(): PromiseLike<{
        data: { user_id: string; workflow_id: string | null } | null;
        error: DatabaseError | null;
      }>;
    };
  };
};

export async function registerDiditSession(table: SessionTable, row: SessionRow) {
  const { error } = await table.insert(row);
  if (!error || error.code !== "23505") return error;

  // Didit reuses unfinished sessions for the same vendor/workflow. A retry
  // must not overwrite the owner or status already recorded by the webhook.
  const existing = await table.select("user_id,workflow_id")
    .eq("session_id", row.session_id).maybeSingle();
  if (existing.error) return existing.error;
  if (
    existing.data?.user_id === row.user_id &&
    existing.data.workflow_id === row.workflow_id
  ) return null;
  return { code: "session_mapping_mismatch" };
}

