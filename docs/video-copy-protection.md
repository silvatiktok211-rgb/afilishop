# Proteção de vídeos — primeira etapa

Esta branch contém apenas a base testável de impressão digital SHA-256 no servidor. Não altera a publicação, o feed, o armazenamento, o banco nem a moderação em produção.

## Integração necessária antes de ativar

- Ler exclusivamente o objeto de upload autorizado e imutável pelo servidor; nunca buscar URL arbitrária fornecida pelo usuário nem aceitar hash declarado pelo cliente. Aplicar timeout, limite de bytes e controle de frequência.
- Persistir uma impressão por versão de objeto em tabela privada, com índice de hash e transação de publicação idempotente. Somente o servidor pode escrever o resultado da análise. Não revelar dados de outros criadores por consultas de hash.
- O Android atualmente publica diretamente em social_videos; substituir ou proteger essa rota e as demais rotas de publicação no banco. A decisão deve ser aplicada também a clientes antigos.
- Manter os vídeos novos em estado de análise até a decisão, com reprocessamento limitado em falhas; não confundir falha de verificação com violação. Verificar o custo do processamento no ambiente existente antes de ativar.
- Arquivos idênticos podem ser classificados como duplicados; vídeos do mesmo autor, conteúdo licenciado e compartilhamentos internos requerem tratamento próprio. Primeira publicação não prova autoria. Não aplicar penalidade automática por mera similaridade.
- Segunda etapa: comparar impressões perceptuais de múltiplos quadros e, se necessário, áudio, para detectar transcodificação, cortes e marcas sobrepostas. Calibrar com vídeos reais e conteúdo legitimamente semelhante; correspondências incertas devem ir à revisão. Vídeos externos nunca cadastrados não são cobertos sem referência licenciada ou denúncia.
- Disponibilizar contestação e denúncias de direitos autorais, preservando a checagem de conteúdo adulto existente e sem criar infraestrutura paga.

## Testes

`node --experimental-strip-types --test tests/video-fingerprint.spec.ts`

Não compilar APK nem aplicar migrações nesta etapa.
