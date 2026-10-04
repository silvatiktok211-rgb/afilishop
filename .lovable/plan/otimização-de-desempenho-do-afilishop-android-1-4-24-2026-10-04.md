# Otimização de desempenho do AfiliShop Android 1.4.24

## Objetivo
Deixar a versão principal do aplicativo mais rápida ao abrir, trocar de tela, rolar listas e reproduzir vídeos, sem alterar visual, login, dados ou regras atuais.

## Implementação
1. **Abertura imediata**
   - Manter o conteúdo já disponível na tela enquanto a atualização acontece em segundo plano.
   - Separar o carregamento essencial da Home dos dados secundários, evitando bloquear a primeira tela.
   - Mostrar falhas reais sem substituir silenciosamente o conteúdo por uma tela vazia.

2. **Navegação e telas**
   - Evitar novas consultas ao retornar para uma aba que já possui dados recentes.
   - Preservar posição e estado das listas durante a navegação.
   - Cancelar buscas antigas quando o usuário muda rapidamente de tela ou pesquisa.

3. **Listas, imagens e vídeos**
   - Paginar listas grandes e usar identificadores estáveis para reduzir reconstruções durante a rolagem.
   - Ajustar cache e carregamento de imagens para o tamanho exibido.
   - Preparar somente o vídeo atual e o próximo, liberando os demais para reduzir travamentos e memória.

4. **Validação**
   - Adicionar testes para cache, deduplicação e atualização em segundo plano.
   - Executar os testes Android existentes e gerar a variante de prévia.
   - Verificar Home, troca de abas, vídeos, perfil, notificações e comportamento com internet lenta/indisponível.

## Detalhes técnicos
- Base tratada como versão principal 1.4.24, conforme confirmação do proprietário.
- Prioridade inicial: `AfiliShopViewModel`, repositórios da Home/vídeos e estados das telas Compose.
- Estratégia: stale-while-revalidate, requisições únicas compartilhadas, TTL curto por recurso e cancelamento estruturado de tarefas.
- Nenhuma migration, alteração visual ou troca de backend faz parte deste trabalho.
