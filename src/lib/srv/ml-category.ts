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

type CategoryRule = {
  slugs: string[];
  strong: string[];
  weak?: string[];
};

function existingSlug(cats: LocalCategory[], candidates: string[]) {
  for (const slug of candidates) {
    const found = cats.find((cat) => norm(cat.slug || "") === norm(slug));
    if (found) return found.id;
  }
  return null;
}

function countMatches(text: string, terms: string[]) {
  let score = 0;
  for (const term of terms) {
    const key = norm(term);
    if (key && text.includes(key)) score += 1;
  }
  return score;
}

/**
 * Mapeia a árvore oficial do Mercado Livre para uma categoria existente da
 * AfiliShop. A regra é determinística e prioriza a categoria mais específica.
 *
 * Ex.: "Casa, Móveis e Decoração > Cozinha > Armários" -> Casa e Cozinha
 *      "Roupas e Acessórios > Vestidos" -> Moda Feminina
 *      "Celulares e Telefones > Smartphones" -> Smartphones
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

  // 1) Primeiro tenta correspondência exata com a folha e os pais oficiais.
  for (let i = pathNames.length - 1; i >= 0; i--) {
    const key = norm(pathNames[i]);
    if (idx.has(key)) return idx.get(key)!;
  }

  const path = norm(pathNames.join(" > "));

  // 2) Regras específicas. Termos "strong" valem mais que termos genéricos.
  // A maior pontuação vence, evitando que um produto seja classificado só pela
  // primeira palavra ampla encontrada na árvore do Mercado Livre.
  const rules: CategoryRule[] = [
    {
      slugs: ["smartphones", "eletronicos"],
      strong: ["smartphone", "celular", "iphone", "telefone celular"],
      weak: ["telefonia"],
    },
    {
      slugs: ["informatica", "eletronicos"],
      strong: ["notebook", "laptop", "computador", "monitor", "impressora", "hardware", "ssd", "placa de video", "placa mae"],
      weak: ["informatica", "perifericos", "acessorios para pc"],
    },
    {
      slugs: ["games", "video-gamer", "eletronicos"],
      strong: ["video game", "videogame", "console", "playstation", "xbox", "nintendo", "controle para console"],
      weak: ["jogos", "gaming"],
    },
    {
      slugs: ["automotivo"],
      strong: ["autopecas", "acessorios para veiculos", "carro", "moto", "pneu", "veiculo"],
      weak: ["automotivo"],
    },
    {
      slugs: ["ferramentas"],
      strong: ["ferramenta", "furadeira", "parafusadeira", "serra", "maquina de solda"],
      weak: ["construcao", "industria"],
    },
    {
      slugs: ["brinquedos"],
      strong: ["brinquedo", "boneca", "carrinho", "lego", "quebra cabeca"],
      weak: ["brincadeiras"],
    },
    {
      slugs: ["moda-bebes-e-infantil", "bebes"],
      strong: ["roupa para bebe", "roupa infantil", "moda infantil", "calcado infantil"],
      weak: ["criancas", "meninas", "meninos"],
    },
    {
      slugs: ["bebes", "moda-bebes-e-infantil"],
      strong: ["bebe", "maternidade", "fralda", "carrinho de bebe", "berco", "mamadeira"],
      weak: ["infantil"],
    },
    {
      slugs: ["pet-shop"],
      strong: ["pet shop", "cachorro", "gato", "racao", "animais"],
      weak: ["pets"],
    },
    {
      slugs: ["esportes"],
      strong: ["fitness", "academia", "futebol", "camping", "bicicleta", "esporte"],
      weak: ["atividade fisica"],
    },
    {
      slugs: ["saude", "beleza-e-cuidados"],
      strong: ["farmacia", "ortopedia", "medidor de pressao", "saude"],
      weak: ["cuidados de saude"],
    },
    {
      slugs: ["perfumaria", "beleza-e-cuidados"],
      strong: ["perfume", "perfumaria", "fragrancia", "colonia"],
      weak: [],
    },
    {
      slugs: ["beleza-e-cuidados", "perfumaria"],
      strong: ["maquiagem", "cosmetico", "cuidado pessoal", "skincare", "cabelo", "beleza"],
      weak: ["higiene pessoal"],
    },
    {
      slugs: ["calcados", "moda-feminina", "moda-masculina"],
      strong: ["calcado", "tenis", "sapato", "sandalia", "chinelo", "bota"],
      weak: [],
    },
    {
      slugs: ["malas-e-bolsas", "moda-feminina", "moda-masculina"],
      strong: ["bolsa", "mala", "mochila", "carteira"],
      weak: [],
    },
    {
      slugs: ["moda-feminina"],
      strong: ["vestido", "saia", "lingerie", "sutia", "moda feminina", "roupa feminina"],
      weak: ["mulher", "feminino"],
    },
    {
      slugs: ["moda-masculina"],
      strong: ["moda masculina", "roupa masculina", "terno", "cueca"],
      weak: ["homem", "masculino"],
    },
    {
      slugs: ["casa-e-cozinha", "casa-e-decoracao"],
      strong: ["cozinha", "armario de cozinha", "panela", "talher", "utensilio de cozinha", "eletrodomestico"],
      weak: ["casa", "utilidades domesticas"],
    },
    {
      slugs: ["casa-e-decoracao", "casa-e-cozinha"],
      strong: ["moveis", "decoracao", "jardim", "quarto", "sala", "banheiro", "cama mesa e banho"],
      weak: ["casa"],
    },
    {
      slugs: ["livros"],
      strong: ["livro", "revista", "quadrinhos"],
      weak: ["literatura"],
    },
    {
      slugs: ["material-escolar"],
      strong: ["material escolar", "papelaria", "caderno", "caneta", "lapis"],
      weak: ["escritorio"],
    },
    {
      slugs: ["eletronicos"],
      strong: ["televisao", "tv", "audio", "fone de ouvido", "caixa de som", "camera", "projetor", "eletronico"],
      weak: ["acessorios eletronicos"],
    },
  ];

  let bestId: string | null = null;
  let bestScore = 0;

  for (const rule of rules) {
    const strongMatches = countMatches(path, rule.strong);
    const weakMatches = countMatches(path, rule.weak || []);
    if (!strongMatches && !weakMatches) continue;

    const score = strongMatches * 5 + weakMatches * 2;
    const id = existingSlug(cats, rule.slugs);
    if (id && score > bestScore) {
      bestScore = score;
      bestId = id;
    }
  }

  if (bestId) return bestId;

  // 3) Fallback semântico conservador: tenta nomes parecidos da própria árvore.
  for (let i = pathNames.length - 1; i >= 0; i--) {
    const key = norm(pathNames[i]);
    if (key.length < 4) continue;
    for (const [localName, id] of idx) {
      if (localName.length < 4) continue;
      if (localName.includes(key) || key.includes(localName)) return id;
    }
  }

  // Se a árvore do ML não fornecer sinal suficiente, o fluxo chamador decide o
  // fallback. Não classificamos aleatoriamente um produto em categoria errada.
  return null;
}
