export async function hasVerifiedAdultAccess(
  supabase: any,
  userId: string,
): Promise<boolean> {
  if (!userId) return false;
  try {
    const result = await supabase.rpc("adult_features_allowed", {_user_id: userId});
    if (!result.error) return result.data === true;
    if (process.env.PROGRESSIVE_AGE_REQUIRED === "true") return false;
    if (!["PGRST202", "42883"].includes(result.error.code)) return false;
    const { data, error } = await supabase
      .from("account_age_assurance")
      .select("status")
      .eq("user_id", userId)
      .maybeSingle();
    return !error && data?.status === "verified_18_plus";
  } catch {
    return false;
  }
}

export function adultAccessDeniedResponse(headers?: HeadersInit) {
  return Response.json(
    {
      ok: false,
      error: "age_verification_required",
      message: "Precisamos confirmar sua idade antes de liberar este recurso.",
    },
    { status: 403, headers },
  );
}

export async function hasSocialAccess(supabase: any, userId: string): Promise<boolean> {
  try {
    const {data,error} = await supabase.rpc("social_features_allowed", {_user_id:userId});
    return !error && data === true;
  } catch { return false; }
}
export async function hasAgeReadAccess(supabase: any, userId: string): Promise<boolean> {
  try {
    const {data,error} = await supabase.rpc("progressive_age_snapshot");
    if (error && process.env.PROGRESSIVE_AGE_REQUIRED !== "true" && ["PGRST202","42883"].includes(error.code)) return hasVerifiedAdultAccess(supabase,userId);
    return !error && data?.user_id===userId && (data.enabled ? data.read_allowed===true : hasVerifiedAdultAccess(supabase,userId));
  } catch {return false;}
}


