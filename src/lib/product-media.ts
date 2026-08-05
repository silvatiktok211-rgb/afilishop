import { supabase } from "@/integrations/supabase/client";

/**
 * Envia uma imagem do usuário (foto de produto ou anexo de comentário).
 * Usa o bucket público `avatars`, na pasta do próprio usuário — a política
 * de storage já permite upload em `<uid>/...` e leitura pública.
 */
export async function uploadProductMedia(file: File, userId: string): Promise<string> {
  if (!file.type.startsWith("image/")) throw new Error("Envie um arquivo de imagem");
  if (file.size > 8 * 1024 * 1024) throw new Error("A imagem deve ter no máximo 8MB");

  const ext = (file.name.split(".").pop() || "jpg").toLowerCase().replace(/[^a-z0-9]/g, "");
  const path = `${userId}/produtos/${Date.now()}-${Math.random().toString(36).slice(2, 8)}.${ext}`;

  const { error } = await supabase.storage.from("avatars").upload(path, file, {
    cacheControl: "31536000",
    upsert: false,
    contentType: file.type,
  });
  if (error) throw new Error(error.message);

  const { data } = supabase.storage.from("avatars").getPublicUrl(path);
  return data.publicUrl;
}
