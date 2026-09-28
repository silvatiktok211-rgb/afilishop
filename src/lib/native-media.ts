import { supabase } from "@/integrations/supabase/client";

/** Upload directly to the application's R2 bucket using a short-lived PUT URL. */
export async function uploadMedia(file: File): Promise<{ key: string; publicUrl: string }> {
  const { data } = await supabase.auth.getSession();
  const token = data.session?.access_token;
  if (!token) throw new Error("Entre na sua conta para enviar arquivos.");
  const response = await fetch("/api/media/presign", { method: "POST", headers: {
    Authorization: `Bearer ${token}`, "Content-Type": "application/json",
  }, body: JSON.stringify({ operation: "upload", contentType: file.type }) });
  if (!response.ok) throw new Error("Não foi possível preparar o envio.");
  const signed = await response.json() as { key: string; publicUrl: string; uploadUrl: string; contentType: string };
  const upload = await fetch(signed.uploadUrl, { method: "PUT", headers: { "Content-Type": signed.contentType }, body: file });
  if (!upload.ok) throw new Error("Não foi possível enviar o arquivo.");
  return { key: signed.key, publicUrl: signed.publicUrl };
}
