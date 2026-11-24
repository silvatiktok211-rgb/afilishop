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

## Integração pendente antes da ativação

O serviço é uma camada reutilizável, mas não deve ser considerado uma proteção completa até que todos os caminhos de escrita passem por ele. A auditoria encontrou gravações diretas no Supabase em:

- Mensagens web e Android.
- Comentários de vídeos.
- Comentários de produtos e respostas.

Esses caminhos precisam chamar a moderação no servidor **antes** do INSERT. RLS deve impedir que clientes gravem diretamente nos caminhos protegidos, usando funções/API autenticadas como único caminho de escrita. Upload de mídia deve ser analisado em fluxo separado; esta primeira etapa classifica texto, não áudio ou vídeo.

## Migração e validação

1. Aplicar a migração `20261124120000_openai_community_moderation.sql` no Supabase de staging.
2. Integrar os pontos de escrita web e Android para moderar antes de inserir.
3. Testar conteúdo permitido, insulto direcionado, ameaça, spam/golpe, falso positivo e indisponibilidade do provedor.
4. Validar revisão administrativa e RLS.
5. Só então ativar `OPENAI_MODERATION_ENABLED=true` no servidor.

Não inserir a chave em `.env.example`, no APK ou no frontend.
