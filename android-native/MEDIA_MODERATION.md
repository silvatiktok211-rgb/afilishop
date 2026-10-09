# Moderação de fotos e vídeos antes da publicação — R2

**Status: código preparado na branch `feat/nsfw-r2-private-staging-2026-10-08`, sem ativação em produção, sem migration aplicada e sem APK gerado.**

## Decisão de arquitetura

- O **Cloudflare R2 continua recebendo e servindo todos os vídeos**. Nada é migrado para outro backend ou para um bucket público da Lovable. O bucket existente é `afilishop-videos` e o playback atual usa `r2-video?key=videos/...` (não CDN pública direta).
- O Supabase/Lovable existente continua guardando posts, usuários, tarefas de análise e histórico de decisões.
- Novos uploads moderados entram em um **bucket R2 PRIVADO e SEPARADO**, sem domínio público nem acesso anônimo.
- Somente objetos aprovados são copiados, pelo servidor, para o **bucket R2 de produção existente**, preservando o endereço de reprodução.
- O upload legado pelo `r2-upload-url` e publicações antigas não foram alterados. **Não ativar o novo fluxo até o antigo endpoint externo e os outros publicadores serem protegidos contra bypass**. O código desse endpoint está fora do repositório.
- As regras de idade não fazem parte desta entrega.

## Fluxo implementado

1. Android autenticado chama `media_moderation_enabled`. Enquanto a flag estiver desligada, preserva o fluxo antigo.
2. Após a futura ativação, `begin_media_upload` cria um manifesto privado de JPEGs (até 35) e MP4; o banco devolve URL futura da função de reprodução R2 existente sem expor o objeto.
3. Para **cada** arquivo, Android solicita `POST /functions/v1/media-moderation` com `action: "upload-url"`, `id`, `path`, `contentType` e `sizeBytes`.
4. A Edge Function valida JWT de usuário, consulta o RPC `media_asset_upload_authorized` (dono, manifest, MIME, tamanho, prazo e estado `draft`) e assina PUT com validade de **10 minutos** exclusivamente para o bucket R2 privado. Credenciais R2 não vão para o APK.
5. Android realiza PUT direto no R2 privado; nunca usa um URL público de staging.
6. `submit_media_upload` grava o post com `is_active=false` e estado `pending`. Arquivos ausentes não são aprovados; nenhum arquivo é declarado analisado apenas pela presença no banco.
7. Worker baixa os objetos do R2 privado, confere tamanho/assinatura/sha256 e analisa **cada JPEG e o MP4 de compatibilidade** em `nsfw-categorize.it`. Processa no máximo dois por invocação; retry/cron preserva o estado.
8. Qualquer resultado positivo `nsfw` ou `porn` é `rejected`, não publica post. Erro, resposta desconhecida, timeout ou falta de cota ficam `pending`, sem aprovação por padrão.
9. Só após **todos** os arquivos aprovados o worker faz PUT condicional dos mesmos caminhos no bucket R2 de produção. Um conflito só é aceito se os bytes já existentes tiverem o SHA-256 correto. O último arquivo confirmado ativa o post.
10. Worker apaga **somente arquivos do bucket privado** após aprovação; drafts sem envio completo são elegíveis após 24 horas, rejeitados após 7 dias. Nenhuma limpeza deve excluir vídeos existentes do bucket público.

## Arquivos principais

- `supabase/functions/media-moderation/r2.ts`: assinatura S3 SigV4, presign privado, GET, PUT condicional, DELETE limitado ao privado.
- `supabase/functions/media-moderation/backend.ts`: verificação de propriedade, emissão de URL assinada, worker e limpeza.
- `supabase/functions/media-moderation/index.ts`: configuração R2 exigida exclusivamente no servidor.
- `supabase/migrations/20261008230000_media_moderation.sql`: tabelas, post guard, manifesto, aprovação, fila, RPC de autorização e URLs do R2 via r2-video. A flag começa **false**. Não cria `media-pending` no Storage Lovable.
- `android-native/source/app/src/main/java/com/afilishop/app/data/AfiliShopRepository.kt`: upload privado autenticado, sem credenciais administrativas.
- `android-native/source/app/src/main/java/com/afilishop/app/ui/AfiliShopViewModel.kt`: fotos e vídeos usam novo caminho somente quando o servidor informar ativação.
- `supabase/tests/media_moderation_r2.mjs`: testes de signing, isolamento dos buckets e limpeza.
- `supabase/sql/activate_media_moderation.sql`: contém **bloqueio explícito** para evitar ativação acidental.

## Configuração necessária antes de uma futura ativação

Variáveis privadas da Edge Function:

- `MEDIA_R2_ACCOUNT_ID`
- `MEDIA_R2_ACCESS_KEY_ID`
- `MEDIA_R2_SECRET_ACCESS_KEY`
- `MEDIA_R2_PRIVATE_STAGING_BUCKET` — **bucket privado dedicado**; jamais usar o atual bucket público
- `MEDIA_R2_PUBLIC_BUCKET` — bucket R2 de produção já utilizado no AfiliShop
- `MEDIA_R2_PUBLIC_BASE_URL` — prefixo EXATO do playback existente: `https://yizrvkcocqvpjjtuqqms.supabase.co/functions/v1/r2-video?key=videos` (sem barra final). Não configurar CDN direta. O worker grava no bucket R2 de produção sob a chave `videos/<userId>/posts/...` e o endpoint `r2-video` fornece a reprodução com GET assinado.
- `MEDIA_MODERATION_WORKER_SECRET` — segredo interno aleatório (32+ caracteres)
- `LOVABLE_SUPABASE_URL` — endpoint do **banco original Lovable Cloud**, distinto do Supabase que hospeda a ponte R2.
- `LOVABLE_SERVICE_ROLE_KEY` — credencial administrativa do **banco Lovable Cloud**, usada exclusivamente no servidor. Nunca compartilhar em chat, GitHub ou APK; não foi cadastrada nem verificada nesta etapa.
- `SUPABASE_URL` da Edge Function é injetado automaticamente pelo Supabase da **ponte R2** e usado somente para chamar a própria função `media-moderation` (não para as consultas à Lovable).

No banco, configurar `private.media_moderation_config.r2_public_base_url` exatamente com o valor de `MEDIA_R2_PUBLIC_BASE_URL`. O `project_url` continua sendo a URL do backend para cron/worker, **não** o URL de reprodução. Não gravar segredos R2 em tabelas públicas ou arquivos versionados.

**Antes de remover o bloqueio de ativação:**

1. Verificar no Cloudflare que staging não permite acesso público; testar leitura anônima negativa inclusive via domínio customizado e `r2.dev`.
2. Testar R2 S3 credentials, CORS/PUT assinado no Android, cópia condicional, CDN, mime e limpeza sem apagar o bucket público.
3. A ponte externa foi localizada no Supabase `yizrvkcocqvpjjtuqqms` (organização `aafillishop`), função `r2-upload-url` previamente inspecionada, que autentica JWT contra `mdfmqslxlpwjczleyfjn`. A função antiga segue ativa **sem alteração**. Antes da ativação, bloquear emissão de PUT direto ao bucket de produção para uploads não moderados e coordenar demais clientes/rotas do site; não interromper `r2-video` nem `r2-delete`.
4. Aplicar e testar migration e Edge Function em ambiente controlado no backend compartilhado; executar testes com conteúdo seguro e conteúdo de teste rejeitado, falha de API, quota, vídeos grandes, carrossel e app fechado. Coordenar site e APKs antigos.
5. Só depois, planejar publicação do Android e habilitar a flag por transação segura. Não iniciar Codemagic ou ativação a partir deste arquivo.

## Descobertas na inspeção de produção (somente leitura)

- `r2-upload-url` no Supabase externo tem JWT da Lovable validado manualmente, `verify_jwt=false` por usar JWT do projeto diferente.
- `r2-video` faz redirecionamento HTTP 302 para GET assinado no R2. Os bytes publicados precisam usar a chave `videos/<owner>/posts/...`.
- O app Android existente usa `r2-upload-url` e `r2-delete`; a nova branch agora usa a reprodução real por `r2-video?key=videos/...` no fluxo moderado.
- **Nenhuma função em produção foi alterada, nenhuma migration aplicada e nenhuma flag ativada.**

## Verificações

Testes isolados propostos:
```sh
node --experimental-strip-types --test supabase/tests/media_moderation_r2.mjs
node --test supabase/tests/media_moderation_provider.mjs
PGLITE_MODULE=/caminho/pglite/dist/index.js node supabase/tests/media_moderation_database.mjs
cd android-native/source && ./gradlew testDebugUnitTest lintDebug
```

A implementação anterior de Lovable Storage tinha testes locais documentados, mas **aqueles resultados não comprovam esta integração nova com o R2**. O envio real R2, o cron e o funcionamento em aparelho ainda exigem validação. O provedor NSFW é externo, gratuito e com limite de chamadas; classificação automática não garante detecção de 100% dos materiais impróprios.
