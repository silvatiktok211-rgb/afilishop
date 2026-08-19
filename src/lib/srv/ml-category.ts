// Server-only helper: map ML category path to an existing AfiliShop category.

import type { SupabaseClient } from "@supabase/supabase-js";

function norm(s: string): string {
  return (s || "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

type LocalCategory = { id: string; name: string; slug: string | null };

function existingSlug(cats: LocalCategory[], candidates: string[]) {
  for (const slug of candidates) {
    const found = cats.find((cat) => norm(cat.slug || "") === norm(slug));
    if (found) return found.id;
  }
  return null;
}

/**
 * Mapeia a árvore oficial do Mercado Livre para uma categoria que realmente
 * exista na AfiliShop. Primeiro tenta nomes/slugs exatos; depois usa famílias
 * semânticas estáveis para diferenças como "Celulares e Telefones" → smartphones.
 */
export async function mapMLCategoryToLocal(
  admin: SupabaseClient,
  pathNames: string[],
): Promise<string | null> {
  if (!pathNames?.length) return null;
  const { data: rows } = await admin.from("categories").select("id,name,slug");
  const cats = ((rows || []) as LocalCategory[]).filter((cat) => cat.id);
  if (!cats.length) return null;

  const idx = new Map<string, string>();
  for (const cat of cats) {
    idx.set(norm(cat.name), cat.id);
    if (cat.slug) idx.set(norm(cat.slug), cat.id);
  }

  // Folha primeiro, depois sobe a árvore oficial do ML.
  for (let i = pathNames.length - 1; i >= 0; i--) {
    const key = norm(pathNames[i]);
    if (idx.has(key)) return idx.get(key)!;
    for (const [localName, id] of idx) {
      if (key.length > 3 && localName.length > 3 && (localName.includes(key) || key.includes(localName))) {
        return id;
      }
    }
  }

  const path = norm(pathNames.join(" "));
  const has = (...terms: string[]) => terms.some((term) => path.includes(norm(term)));

  if (has("celular", "smartphone", "telefone", "iphone"))
    return existingSlug(cats, ["smartphones", "eletronicos"]);
  if (has("computador", "informatica", "notebook", "laptop", "monitor", "impressora", "hardware"))
    return existingSlug(cats, ["informatica", "eletronicos"]);
  if (has("video game", "videogame", "console", "jogos", "gaming"))
    return existingSlug(cats, ["games", "video-gamer", "eletronicos"]);
  if (has("televis", "audio", "camera", "eletronico", "fone", "caixa de som"))
    return existingSlug(cats, ["eletronicos"]);
  if (has("auto", "carro", "moto", "veiculo", "automot"))
    return existingSlug(cats, ["automotivo"]);
  if (has("ferrament", "construcao", "industria"))
    return existingSlug(cats, ["ferramentas"]);
  if (has("bebe", "infantil", "maternidade"))
    return existingSlug(cats, ["bebes", "moda-bebes-e-infantil"]);
  if (has("brinquedo"))
    return existingSlug(cats, ["brinquedos", "bebes"]);
  if (has("pet", "cachorro", "gato", "animais"))
    return existingSlug(cats, ["pet-shop"]);
  if (has("esporte", "fitness", "academia", "camping", "futebol"))
    return existingSlug(cats, ["esportes"]);
  if (has("saude", "farmacia", "ortopedia"))
    return existingSlug(cats, ["saude", "beleza-e-cuidados"]);
  if (has("perfume", "perfumaria"))
    return existingSlug(cats, ["perfumaria", "beleza-e-cuidados", "beleza"]);
  if (has("beleza", "cuidado pessoal", "maquiagem", "cosmetico"))
    return existingSlug(cats, ["beleza-e-cuidados", "beleza", "perfumaria"]);
  if (has("calcado", "tenis", "sapato", "sandalia"))
    return existingSlug(cats, ["calcados", "moda-feminina", "moda-masculina"]);
  if (has("bolsa", "mala", "mochila"))
    return existingSlug(cats, ["malas-e-bolsas", "moda-feminina", "moda-masculina"]);
  if (has("moda feminina", "roupa feminina", "mulher"))
    return existingSlug(cats, ["moda-feminina"]);
  if (has("moda masculina", "roupa masculina", "homem"))
    return existingSlug(cats, ["moda-masculina"]);
  if (has("roupa", "moda", "vestuario"))
    return existingSlug(cats, ["moda-feminina", "moda-masculina"]);
  if (has("casa", "cozinha", "eletrodomest", "utilidades domesticas"))
    return existingSlug(cats, ["casa-e-cozinha", "casa-e-decoracao"]);
  if (has("decoracao", "moveis", "jardim"))
    return existingSlug(cats, ["casa-e-decoracao", "casa-e-cozinha"]);
  if (has("livro", "revista"))
    return existingSlug(cats, ["livros"]);
  if (has("papelaria", "material escolar", "escritorio"))
    return existingSlug(cats, ["material-escolar"]);

  return existingSlug(cats, ["outros"]);
}
