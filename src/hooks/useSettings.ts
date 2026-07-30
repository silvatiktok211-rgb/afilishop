import { supabase } from "@/integrations/supabase/client";
import { useSharedResource } from "@/lib/shared-store";

export const SITE_SETTINGS_KEY = "site_settings";

const EMPTY: Record<string, any> = {};

export function useSettings() {
  const { data: settings, loading, refresh } = useSharedResource<Record<string, any>>(
    SITE_SETTINGS_KEY,
    async () => {
      const { data, error } = await supabase.from("site_settings").select("*");
      if (error) throw error;
      const s: Record<string, any> = {};
      (data ?? []).forEach((item: any) => {
        s[item.key] = item.value;
      });
      return s;
    },
    { ttl: 300_000, fallback: EMPTY },
  );

  return { settings, loading, refresh };
}
