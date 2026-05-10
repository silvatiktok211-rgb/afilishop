import { useState, useEffect } from "react";
import { supabase } from "@/integrations/supabase/client";

export function useSettings() {
  const [settings, setSettings] = useState<Record<string, any>>({});
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let isMounted = true;
    async function load() {
      const { data } = await supabase.from("site_settings").select("*");
      if (data && isMounted) {
        const s: Record<string, any> = {};
        data.forEach(item => { s[item.key] = item.value; });
        setSettings(s);
      }
      if (isMounted) setLoading(false);
    }
    load();
    return () => { isMounted = false; };
  }, []);

  return { settings, loading };
}
