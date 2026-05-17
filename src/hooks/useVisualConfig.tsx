import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";

export type LoginConfig = {
  mode: "logo" | "full";
  background_url: string;
};

export type SplashConfig = {
  image_url: string;
  enabled: boolean;
};

export function useLoginConfig() {
  const [config, setConfig] = useState<LoginConfig>({ mode: "logo", background_url: "" });
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let mounted = true;
    (async () => {
      const { data } = await supabase
        .from("site_settings")
        .select("value")
        .eq("key", "login_config")
        .maybeSingle();
      if (mounted && data?.value) setConfig(data.value as LoginConfig);
      if (mounted) setLoading(false);
    })();
    return () => { mounted = false; };
  }, []);

  return { config, loading };
}

export function useSplashConfig() {
  const [config, setConfig] = useState<SplashConfig>({ image_url: "", enabled: true });
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let mounted = true;
    (async () => {
      const { data } = await supabase
        .from("site_settings")
        .select("value")
        .eq("key", "splash_config")
        .maybeSingle();
      if (mounted && data?.value) {
        const v = data.value as Partial<SplashConfig>;
        setConfig({ image_url: v.image_url || "", enabled: v.enabled !== false });
      }
      if (mounted) setLoading(false);
    })();
    return () => { mounted = false; };
  }, []);

  return { ...config, loading };
}
