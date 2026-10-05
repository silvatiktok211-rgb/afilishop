export async function hasVerifiedAdultAccess(
  supabase: any,
  userId: string,
): Promise<boolean> {
  if (!userId) return false;
  try {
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
