import { uploadMedia } from "@/lib/native-media";

/**
 * Envia uma imagem do usuário (foto de produto ou anexo de comentário).
 * Usa o bucket público `avatars`, na pasta do próprio usuário — a política
 * de storage já permite upload em `<uid>/...` e leitura pública.
 */
export async function uploadProductMedia(file: File, userId: string): Promise<string> {
  if (!file.type.startsWith("image/")) throw new Error("Envie um arquivo de imagem");
  if (file.size > 8 * 1024 * 1024) throw new Error("A imagem deve ter no máximo 8MB");

  void userId;
  return (await uploadMedia(file)).publicUrl;
}
