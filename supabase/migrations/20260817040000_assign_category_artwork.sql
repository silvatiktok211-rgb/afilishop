begin;

-- Use the approved AfiliShop artwork for every existing category.
-- Root-relative URLs work in both preview and production.
update public.categories as category
set icon = artwork.asset_path
from (
  values
    ('automotivo', '/categories/automotivo.webp'),
    ('bebes', '/categories/bebes-infantil.webp'),
    ('beleza-e-cuidados', '/categories/beleza-cuidados.webp'),
    ('brinquedos', '/categories/brinquedos.webp'),
    ('calcados', '/categories/moda.webp'),
    ('casa-e-cozinha', '/categories/casa-cozinha.webp'),
    ('casa-e-decoracao', '/categories/casa-decoracao.webp'),
    ('eletronicos', '/categories/eletronicos.webp'),
    ('esportes', '/categories/esportes.webp'),
    ('ferramentas', '/categories/ferramentas.webp'),
    ('games', '/categories/games.webp'),
    ('informatica', '/categories/informatica.webp'),
    ('livros', '/categories/livros.webp'),
    ('malas-e-bolsas', '/categories/moda.webp'),
    ('material-escolar', '/categories/material-escolar.webp'),
    ('moda-bebes-e-infantil', '/categories/bebes-infantil.webp'),
    ('moda-feminina', '/categories/moda.webp'),
    ('moda-masculina', '/categories/moda.webp'),
    ('ofertas-do-dia', '/categories/promocoes-ofertas.webp'),
    ('outros', '/categories/outros.webp'),
    ('perfumaria', '/categories/beleza-cuidados.webp'),
    ('pet-shop', '/categories/pet-shop.webp'),
    ('promocoes', '/categories/promocoes-ofertas.webp'),
    ('saude', '/categories/saude.webp'),
    ('smartphones', '/categories/smartphones.webp'),
    ('video-gamer', '/categories/games.webp')
) as artwork(slug, asset_path)
where category.slug = artwork.slug;

commit;
