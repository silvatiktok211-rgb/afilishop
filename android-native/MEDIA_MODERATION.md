# Moderação de fotos e vídeos antes da publicação — R2

**Status: código preparado na branch `feat/nsfw-r2-private-staging-2026-10-08`, sem ativação em produção, sem migration aplicada e sem APK gerado.**

## Decisão de arquitetura

- O **Cloudflare R2 continua recebendo e servindo todos os vídeos**. Nada é migrado para outro backend ou para um bucket público da Lovable.
- O Supabase/Lovable existente continua guardando posts, usuários, tarefas de análise e histórico de decisões.
- Novos uploads moderados entram em um **bucket R2 PRIVADO e SEPARADO**, sem domínio público nem acesso anônimo.
- Somente objetos aprovados são copiados, pelo servidor, para o **bucket público R2 existente**, preservando o endereço de reprodução.
- O upload legado pelo `r2-upload-url` e publicações antigas não foram alterados. **Não ativar o novo fluxo até o antigo endpoint externo e os outros publicadores serem protegidos contra bypass**. O código desse endpoint está fora do repositório.
- As regras de idade não fazem parte desta entrega.

## Fluxo implementado

1. Android autenticado chama `media_moderation_enabled`. Enquanto a flag estiver desligada, preserva o fluxo antigo.
2. Após a futura ativação, `begin_media_upload` cria um manifesto privado de JPEGs (até 35) e MP4; o banco devolve URL futura do R2 público sem expor o objeto.
3. Para **cada** arquivo, Android solicita `POST /functions/v1/media-moderation` com `action: "upload-url"`, `id`, `path`, `contentType` e `sizeBytes`.
4. A Edge Function valida JWT de usuário, consulta o RPC `media_asset_upload_authorized` (dono, manifest, MIME, tamanho, prazo e estado `draft`) e assina PUT com validade de **10 minutos** exclusivamente para o bucket R2 privado. Credenciais R2 não vão para o APK.
5. Android realiza PUT direto no R2 privado; nunca usa um URL público de staging.
6. `submit_media_upload` grava o post com `is_active=false` e estado `pending`. Arquivos ausentes não são aprovados; nenhum arquivo é declarado analisado apenas pela presença no banco.
7. Worker baixa os objetos do R2 privado, confere tamanho/assinatura/sha256 e analisa **cada JPEG e o MP4 de compatibilidade** em `nsfw-categorize.it`. Processa no máximo dois por invocação; retry/cron preserva o estado.
8. Qualquer resultado positivo `nsfw` ou `porn` é `rejected`, não publica post. Erro, resposta desconhecida, timeout ou falta de cota ficam `pending`, sem aprovação por padrão.
9. Só após **todos** os arquivos aprovados o worker faz PUT condicional dos mesmos caminhos no bucket público R2. Um conflito só é aceito se os bytes já existentes tiverem o SHA-256 correto. O último arquivo confirmado ativa o post.
10. Worker apaga **somente arquivos do bucket privado** após aprovação; drafts sem envio completo são elegíveis após 24 horas, rejeitados após 7 dias. Nenhuma limpeza deve excluir vídeos existentes do bucket público.

## Arquivos principais

- `supabase/functions/media-moderation/r2.ts`: assinatura S3 SigV4, presign privado, GET, PUT condicional, DELETE limitado ao privado.
- `supabase/functions/media-moderation/backend.ts`: verificação de propriedade, emissão de URL assinada, worker e limpeza.
- `supabase/functions/media-moderation/index.ts`: configuração R2 exigida exclusivamente no servidor.
- `supabase/migrations/20261008230000_media_moderation.sql`: tabelas, post guard, manifesto, aprovação, fila, RPC de autorização e URLs do R2. A flag começa **false**. Não cria `media-pending` no Storage Lovable.
- `android-native/source/app/src/main/java/com/afilishop/app/data/AfiliShopRepository.kt`: upload privado autenticado, sem credenciais administrativas.
- `android-native/source/app/src/main/java/com/afilishop/app/ui/AfiliShopViewModel.kt`: fotos e vídeos usam novo caminho somente quando o servidor informar ativação.
- `supabase/tests/media_moderation_r2.mjs`: testes de signing, isolamento dos buckets e limpeza.
- `supabase/sql/activate_media_moderation.sql`: contém **bloqueio explícito** para evitar ativação acidental.

## Configuração necessária antes de uma futura ativação

Variáveis privadas da Edge Function:

- `R2_ACCOUNT_ID`
- `R2_ACCESS_KEY_ID`
- `R2_SECRET_ACCESS_KEY`
- `R2_PRIVATE_STAGING_BUCKET` — **bucket privado dedicado**; jamais usar o atual bucket público
- `R2_PUBLIC_BUCKET` — bucket público R2 já utilizado no AfiliShop
- `R2_PUBLIC_BASE_URL` — o mesmo prefixo de `playbackUrl` que a ponte existente devolve
- `MEDIA_MODERATION_WORKER_SECRET` — segredo interno aleatório (32+ caracteres)
- `SUPABASE_URL` / `SUPABASE_SERVICE_ROLE_KEY` do **mesmo backend existente**, apenas no servidor

No banco, configurar `private.media_moderation_config.r2_public_base_url` exatamente com o valor de `R2_PUBLIC_BASE_URL`. O `project_url` continua sendo a URL do backend para cron/worker, **não** o URL de reprodução. Não gravar segredos R2 em tabelas públicas ou arquivos versionados.

**Antes de remover o bloqueio de ativação:**

1. Verificar no Cloudflare que staging não permite acesso público; testar leitura anônima negativa inclusive via domínio customizado e `r2.dev`.
2. Testar R2 S3 credentials, CORS/PUT assinado no Android, cópia condicional, CDN, mime e limpeza sem apagar o bucket público.
3. Revisar e endurecer o endpoint externo `r2-upload-url` e demais clientes/rotas do site: quando a moderação for ativada, nenhum deles pode gerar URL pública ou inserir post por fora da análise. Isso **ainda não foi feito** nesta branch, porque o código da ponte está em outro projeto.
4. Aplicar e testar migration e Edge Function em ambiente controlado no backend compartilhado; executar testes com conteúdo seguro e conteúdo de teste rejeitado, falha de API, quota, vídeos grandes, carrossel e app fechado. Coordenar site e APKs antigos.
5. Só depois, planejar publicação do Android e habilitar a flag por transação segura. Não iniciar Codemagic ou ativação a partir deste arquivo.

## Verificações

Testes isolados propostos:
```sh
node --experimental-strip-types --test supabase/tests/media_moderation_r2.mjs
node --test supabase/tests/media_moderation_provider.mjs
PGLITE_MODULE=/caminho/pglite/dist/index.js node supabase/tests/media_moderation_database.mjs
cd android-native/source && ./gradlew testDebugUnitTest lintDebug
```

A implementação anterior de Lovable Storage tinha testes locais documentados, mas **aqueles resultados não comprovam esta integração nova com o R2**. O envio real R2, o cron e o funcionamento em aparelho ainda exigem validação. O provedor NSFW é externo, gratuito e com limite de chamadas; classificação automática não garante detecção de 100% dos materiais impróprios.
