# Painel da empresa — Android nativo

O painel empresarial fica separado do Analytics do criador e da experiência pessoal.

## Métricas usadas

- visualizações de produtos;
- cliques em produtos;
- CTR real (`cliques / visualizações`);
- visualizações de vídeos no período;
- visualizações e curtidas acumuladas;
- quantidade de produtos e vídeos;
- ranking dos produtos com mais interesse.

Os dados avançados vêm da RPC autenticada `get_creator_vip_analytics`, já existente no backend. O cliente Android não inventa vendas nem conversões de compra: enquanto não houver rastreamento real de venda, o funil termina em clique.

## UX

- períodos de 7 e 30 dias;
- empresa/loja destacada no topo;
- selo quando a loja é verificada;
- funil comercial separado das métricas de conteúdo;
- card “Oportunidade agora” com recomendação baseada nos dados;
- fallback para catálogo e alcance quando as métricas avançadas não estiverem disponíveis.
