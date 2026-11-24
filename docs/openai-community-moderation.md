# OpenAI — moderação de comentários e mensagens

Esta branch foi criada a partir do commit da versão Android 1.4.24:
`b11c00db71ae69a502c855d33cacc327abdc3283`.

## O que foi preparado

- Serviço server-only em `src/lib/srv/openai-moderation.server.ts`.
- Integração HTTP com `POST https://api.openai.com/v1/moderations`.
- Modelo `omni-moderation-latest`.
- Decisões separadas: `allow`, `review` e `block`.
- Registro de metadados sem armazenar o texto privado.
- Migração SQL para a tabela `content_moderation_events`.

## Configuração no servidor

Defina os secrets no ambiente do backend (não no Android, não em variáveis VITE e não em arquivos versionados):

```env
OPENAI_API_KEY=...
OPENAI_MODERATION_ENABLED=true
```

Mantenha `OPENAI_MODERATION_ENABLED=false` até a migração e todos os pontos de envio estarem implantados e testados. A chave deve ser criada no painel da OpenAI e guardada no gerenciador de secrets do ambiente de produção.

## Política inicial

- Bloqueio: assédio, ameaça, ódio, conteúdo sexual explícito e violência gráfica, incluindo categorias de risco envolvendo menores.
- Revisão: autolesão, violência não gráfica e conteúdo ilícito sem violência.
- Permitido: demais conteúdos.
- Falha ou indisponibilidade da OpenAI: decisão `review`; o chamador deve impedir a publicação/envio quando a moderação estiver ativada.

A classificação é um sinal de segurança, não substitui revisão humana. Não se deve suspender contas automaticamente com base em um único evento.

## Pontos de escrita já encaminhados nesta branch

- Chat web: pré-verificação no servidor antes do INSERT.
- Chat Android nativo: envia pela rota autenticada `/api/mobile/community`, que modera antes do INSERT.
- Comentários web de vídeos: usam a função de servidor autenticada `addVideoComment`.
- Comentários web de produtos e respostas: usam `addProductComment` no servidor.
- Comentários Android de vídeos e produtos: usam ações autenticadas da rota mobile, com moderação antes do INSERT.
- Mensagens e comentários são classificados no servidor; a chave da OpenAI nunca é enviada ao app.

## Limitações que ainda exigem validação

- As políticas RLS atuais precisam ser auditadas para impedir INSERT direto por clientes que ignorem as telas oficiais e chamem o Supabase REST diretamente. A integração das telas não substitui essa proteção.
- Uploads de imagens, vídeos e áudios não são classificados nesta etapa; apenas o texto associado é moderado.
- O fluxo antigo de moderação de mensagens e a tabela `message_flags` precisam ser conferidos com o painel administrativo para confirmar a fila de revisão.
- A tabela `content_moderation_events` registra metadados e categorias, não o texto privado. A equipe deve definir como revisores autorizados terão acesso ao conteúdo sinalizado sem expor conversas a administradores desnecessários.

## Migração e validação

1. Aplicar a migração `20261124120000_openai_community_moderation.sql` no Supabase de staging.
2. Configurar os secrets no ambiente de staging.
3. Auditar RLS e remover caminhos de INSERT direto que permitam contornar as rotas autenticadas.
4. Testar comentários e mensagens pelo site e pelo APK, incluindo respostas, bloqueios e anexos.
5. Testar conteúdo permitido, assédio, ameaça, discurso de ódio, conteúdo sexual, spam/golpe, falso positivo e indisponibilidade do provedor.
6. Validar logs, privacidade, painel de revisão e comportamento de falha.
7. Só então ativar `OPENAI_MODERATION_ENABLED=true` em produção.

Não inserir a chave em `.env.example`, no APK ou no frontend.
