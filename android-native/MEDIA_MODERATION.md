# Moderação de fotos e vídeos antes de publicar

**08/10/2026: revisão corrigiu o destino da mídia; ativação bloqueada.** Não executar migração/deploy/ativação agora, não iniciar Codemagic nem gerar APK. Os 5 créditos Lovable continuam reservados para o problema da tabela de proteção de menores. Esta integração é independente daquela correção.

## Correção após revisão do fluxo R2

O usuário confirmou que o R2 deve continuar recebendo e servindo os vídeos. O fluxo existente no Android é `r2-upload-url` → URL assinada → PUT direto no R2 → `playbackUrl` → registro do post no banco Lovable. A função de URLs assinadas está no projeto `yizrvkcocqvpjjtuqqms`; seu código não está na árvore Git desta branch.

A proposta anterior alterava esse fluxo: `media-pending` no Storage Lovable → análise → cópia para o bucket público `videos` no mesmo Storage. Isso foi uma mudança de arquitetura indevida. O adaptador `backend.ts` e a migração abaixo ainda representam essa proposta, **não uma integração revisada com o R2**. Os testes descritos validam a proposta anterior e não certificam moderação no R2.

O destino aprovado para a revisão é: upload temporário privado no próprio R2 → análise no servidor → liberação da mídia aprovada no R2 → registro/status no banco existente. O banco Lovable continua com os metadados e as regras de publicação; o R2 continua com os arquivos. Logo, visual, login e navegação não participam dessa mudança.

Não desligar `r2-upload-url` nem mudar vídeos já publicados como etapa genérica de implantação. É necessário inspecionar e adaptar o endpoint existente para a moderação e garantir que novos envios não escapem dela quando for ativada. Enquanto a integração está adiada, o fluxo existente continua funcionando.

O script de ativação foi bloqueado explicitamente para impedir o acionamento acidental do destino errado. Só remover esse bloqueio depois de adaptar e testar o upload, a análise, a promoção e a limpeza no R2. O adaptador de classificação `provider.ts` pode ser reutilizado; a publicação via Storage Lovable precisa ser substituída.

## Diagnóstico e escopo

Antes, o Android enviava vídeos para o uploader público R2 e fotos para o Storage público, e inseria diretamente em `social_videos`. Não havia análise de mídia antes da publicação. Apenas esconder a linha do post não protegeria um arquivo com URL pública.

O fluxo novo usa o backend Supabase/Lovable existente, uma Edge Function TypeScript/Deno, PostgreSQL e `fetch` nativo. Não adiciona SDK, login, navegação ou serviço de banco. Não muda o ranking local do feed nem chama modelos no caminho do feed.

## 1. Dados

Migração: `supabase/migrations/20261008230000_media_moderation.sql`.

| Estrutura | Campos / finalidade |
|---|---|
| `social_videos` | `moderation_status`: pending/approved/rejected; `moderation_result`: JSON com decisão por arquivo; `is_nsfw`: boolean |
| `private.media_jobs` | Autor, diretório, quantidade de fotos, estado, lease, tentativas, próxima tentativa, motivo, confirmação de limpeza |
| `private.media_assets` | Caminho, ordem, MIME, decisão, resultado, SHA-256 dos bytes analisados, confirmação de cópia pública |
| `private.media_moderation_logs` | Submissão, decisões por arquivo, falhas/tentativas, publicação; acesso restrito ao servidor |
| `private.media_moderation_config` | Flag inicialmente **false**, URL do projeto configurada no momento da ativação |
| bucket `media-pending` | **Privado**, limite por arquivo 40 MB; JPEG e MP4 produzidos pelo publicador nativo |

Posts antigos são marcados `approved` com `source: legacy_unscanned`, exclusivamente para compatibilidade. Isso **não significa que foram analisados**. Novas publicações passam obrigatoriamente pela fila quando a flag estiver ativada.

## 2. Envio para a API

Função executável: `categorize()` em `supabase/functions/media-moderation/provider.ts`.

```ts
const form = new FormData();
form.append("image", file, name);
const response = await fetch("https://nsfw-categorize.it/api/upload", {
  method: "POST", body: form, signal: AbortSignal.timeout(25_000),
});
```

Não definir `Content-Type` manualmente: o `FormData` gera o boundary. Não há API key para essa integração gratuita. O backend baixa exclusivamente os objetos registrados no manifesto; não busca URLs arbitrárias fornecidas pelo cliente.

O provedor documenta imagens e vídeo inteiro no mesmo campo, com análise interna de frames. Escolhi enviar o MP4 inteiro, uma das alternativas do pedido. A documentação não garante uma quantidade específica de frames; este código não afirma que extrai exatamente 3–5 frames. O carrossel analisa **cada JPEG na ordem original e também seu MP4 de compatibilidade**. Aprovar só as fotos deixaria o MP4 sem verificação.

O Android já converte a seleção aceita pelo aparelho para JPEG/MP4 antes do envio; a seleção/preview e a ordem não mudam.

## 3. Decisão

`decide()` aplica:

```text
status OK e nsfw=true OU porn=true OU classification nsfw/porn → rejected
status OK, classification neutral, nsfw=false e porn=false → approved
qualquer outra resposta, timeout, erro HTTP/JSON ou NOQUOTA → pending
```

Flags positivas vencem um rótulo contraditório. Respostas incompletas/desconhecidas nunca aprovam. Não foram inventados limiares de confiança ou punições de conta.

## 4. Atualização automática

```text
Android → begin_media_upload(contagem de fotos)
  servidor verifica as permissões existentes e cria UUID/manifesto/caminhos
Android → upload em media-pending, com x-upsert=false
Android → submit_media_upload(id, descrição/produto/categoria)
  servidor valida todos os objetos, sela o manifesto e cria post pending/is_active=false
Android → solicita início da Edge Function; cron cobre falhas/fechamento do app
worker → claim_media_job: lease exclusivo e recuperável após expiração
worker → baixa e valida assinatura/tamanho dos arquivos; calcula SHA-256; categoriza
worker → record_media_asset: salva decisão e log
  qualquer rejeição → post rejected/is_nsfw=true/is_active=false
  tudo limpo → approved/is_active=false; começa promoção
worker → verifica SHA-256 e copia cada arquivo para o bucket público videos
worker → mark_media_published
  somente a última cópia confirmada ativa o post
```

São processados dois arquivos por invocação. Progresso fica no banco, sem reanalisar arquivos já aprovados. Continuações aceleram a fila; o cron retoma se a função morrer ou atingir limites da plataforma. Erros aguardam 5 minutos; `NOQUOTA` aguarda 24 horas. A fila continua sem o aplicativo aberto.

RLS e triggers impedem inserir um post aprovado diretamente, falsificar os campos de análise, trocar a URL de mídia aprovada ou ativar uma promoção incompleta. Objetos privados ficam imutáveis após submissão. As funções que registram aprovação e promovem arquivos são exclusivas da `service_role`; credenciais de serviço nunca entram no APK.

Arquivos temporários aprovados são removidos pela API de Storage após publicação. Rascunhos abandonados expiram em 24 horas; arquivos rejeitados expiram após 7 dias. Resultados/logs permanecem no banco. Falhas de limpeza são retomadas pelo cron. Posts que aguardam a API permanecem privados.

Feed e perfil atuais já consultam `is_active=true`; a política adicional só permite leitura de posts aprovados. O autor consulta andamento pelo RPC `media_upload_status`, não por uma URL pública do arquivo pendente.

## 5. Feedback no Android

| Situação | Mensagem |
|---|---|
| Pendente | Sua publicação está em análise. Ela ficará disponível após a aprovação. |
| Sem cota | A análise está sem cota no momento. Sua publicação continua pendente e será tentada novamente. |
| Rejeitado | Esta mídia foi bloqueada por conteúdo impróprio. Ela não foi publicada. |
| Aprovado e todos os arquivos copiados | Publicação criada. |

O aplicativo salva o ID antes da submissão para recuperar uma resposta perdida. Ao reabrir o publicador, consulta a última submissão dessa conta. Durante o envio atual, acompanha o resultado por até um minuto; continuar o processamento não depende dessa consulta. Uma publicação antiga aprovada não fecha nem apaga um novo rascunho.

Arquivos Android alterados: `data/MediaModeration.kt`, `data/AfiliShopRepository.kt`, `ui/AfiliShopViewModel.kt`, `ui/screens/UploadScreen.kt`. Também foi corrigido o roteamento do MP4 de carrossel para manter todas as páginas no mesmo Storage; o uploader R2 permanece para vídeos avulsos do fluxo antigo enquanto a ativação está adiada.

## 6. Testes e implantação futura

Comandos de testes sem conexão de produção:

```sh
node --test supabase/tests/media_moderation_provider.mjs
PGLITE_MODULE=/caminho/pglite/dist/index.js node supabase/tests/media_moderation_database.mjs
cd android-native/source
./gradlew testDebugUnitTest lintDebug compileDebugAndroidTestKotlin
```

Resultados: 12 testes do adaptador/worker/endpoint; 34 verificações PostgreSQL, incluindo RLS, acesso VIP/admin existente, idempotência, lease, quota, carrossel completo, promoção, proteção contra adulteração, limpeza e bloqueio da ativação durante a revisão R2. Android: 202 testes, 201 passaram e 1 snapshot opcional foi ignorado; lint sem erros (91 avisos e 6 hints), testes de interface compilados. TypeScript do adaptador, worker e backend validado em modo estrito; `deno check index.ts` passou com Deno 2.9.6. A compilação dos testes de interface não equivale a executá-los em aparelho.

Teste real do provedor: uma imagem JPEG cinza 32×32 e um MP4 cinza sintético de 1 segundo receberam HTTP 200, `OK`, `neutral`, `nsfw=false`, `porn=false`. Nenhuma foto/vídeo de usuário foi enviada durante esses testes. Isso verifica o contrato em arquivos pequenos, não a precisão do classificador nem o processamento de uploads grandes no ambiente hospedado.

Sequência anterior de implantação, **suspensa pela revisão R2 acima**. Não executar enquanto o adaptador ainda publicar no Storage Lovable:

1. Conferir as políticas efetivas do projeto hospedado, aplicar a migração e implantar `media-moderation` com `--no-verify-jwt`. A função valida JWT/autor pelo servidor de autenticação e RPC; o worker usa segredo próprio, longo e privado.
2. Configurar `MEDIA_MODERATION_WORKER_SECRET` na função, e os segredos `media_project_url` / `media_worker_secret` no Vault. As URLs e o segredo do worker precisam coincidir. `SUPABASE_URL` e `SUPABASE_SERVICE_ROLE_KEY` ficam exclusivamente no servidor.
3. Habilitar as extensões existentes de cron/pg_net/Vault e conferir capacidade do bucket `videos` para os MP4 até 40 MB. Não há dependência nova em JavaScript.
4. Inspecionar o código de `r2-upload-url` e preservar o recebimento e a reprodução de vídeos no R2. Adaptar a moderação nesse fluxo e atualizar os publicadores compatíveis antes da ativação. Seu código não está neste repositório. Não executar a proposta anterior que desviava os vídeos para o Storage Lovable; a integração R2 ainda precisa ser implementada e certificada de ponta a ponta.
5. Publicar uma versão Android compatível; o rollout de texto anterior também depende de seus RPCs/migração separados. Não gerar APK agora.
6. Rodar `supabase/sql/activate_media_moderation.sql` somente após verificar função, segredo, scheduler, URLs e uploads num ambiente controlado. Ele agenda retomadas/limpeza e liga a flag. Validar com o app fechado, indisponibilidade da API e leitura anônima dos arquivos pendentes.

Antes da ativação, apenas a ausência específica do novo RPC (`404/PGRST202`) permite compatibilidade com o fluxo antigo. Erros de rede/permissão não desligam o filtro. Uma instalação que já observou o filtro ativo também não interpreta RPC ausente como permissão para publicar sem análise.

A página do provedor informa cotas gratuitas contraditórias (200 e 10 chamadas/dia por IP); os dois testes pequenos retornaram quota 199 e 198. Não presumir cota ilimitada, capacidade de produção ou um SLA. Uso via servidor concentra chamadas no IP de saída. Falta de cota deve continuar retendo publicação pendente.

Este classificador NSFW não verifica idade nem substitui a proteção de menores, cuja correção segue reservada para os 5 créditos Lovable.

Fontes verificadas em 08/10/2026: https://nsfw-categorize.it/ ; https://supabase.com/docs/guides/functions/limits ; https://supabase.com/docs/guides/functions/background-tasks ; https://supabase.com/docs/guides/functions/schedule-functions .
