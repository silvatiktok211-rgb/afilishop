# Filtro e punições de comentários e DM

Implementação na branch `test/android-1-4-24-no-age-gate`, no Android e no banco Lovable existentes. Não há servidor, SDK ou modelo novo. A moderação é determinística e executada no PostgreSQL antes de publicar texto.

## Pendência registrada em 08/10/2026 — ativação adiada

**Decisão do usuário:** reservar os **5 créditos restantes na Lovable** para terminar o problema já em andamento na tabela de proteção de menores. Não usar esses créditos para ativar a moderação de comentários/DM agora.

- O código de filtro, strikes e bloqueio bilateral fica guardado nesta branch; a migration de moderação continua pendente no backend.
- Prioridade atual: concluir a correção da tabela de proteção de menores que o usuário já está tratando com a Lovable. Não confundir essa pendência anterior com a nova migration de moderação.
- Retomar a ativação de `20261008210000_social_text_safety.sql` quando o usuário pedir para continuar esta parte. A instrução abaixo é para essa retomada, não para executar agora.
- Ao preparar um próximo APK, conferir essa dependência: os novos RPCs de moderação exigem a migration no banco; código publicado não significa recurso ativado no Lovable.
- Não iniciar uma compilação no Codemagic por causa desta anotação.

## Ativação no backend — para retomada futura

O código está pronto, mas **a migration não foi aplicada ao Lovable nesta sessão**. Não há ferramenta conectada com acesso administrativo ao banco. Aplicar `supabase/migrations/20261008210000_social_text_safety.sql` no mesmo projeto que o site/Android já usam, antes de instalar o APK com os novos RPCs. A migration termina com `NOTIFY pgrst, 'reload schema'`.

Dependências existentes: `messages`, `conversations`, `video_comments`, `product_comments`, `message_likes`, `message_reactions`, `storage.objects`, `account_age_assurance`; funções `account_is_active`, `social_features_allowed`, `has_role`, `is_blocked_between`, `admin_moderate_user`. As migrações anteriores de conta, comentários, chat, anexos e moderação devem estar presentes. Nenhuma regra de idade, login ou configuração do backend é substituída aqui.

Mensagem para a Lovable:

> Aplique a migration `20261008210000_social_text_safety.sql` da branch `test/android-1-4-24-no-age-gate` no backend compartilhado atual. Antes, confira as tabelas/funções dependentes listadas em `android-native/SOCIAL_TEXT_SAFETY.md`. Preserve as políticas e migrations anteriores. Valide os RPCs `submit_social_text`, `moderated_edit_social_text`, a recusa de texto proibido sem publicar uma linha, o strike persistido, o bloqueio bilateral e a revisão administrativa. Não migre o projeto, não recrie dados nem altere login/idade/layout. O código foi validado localmente, mas ainda não foi aplicado ao banco hospedado.

Sites/APKs antigos que escrevem diretamente nas tabelas também terão o conteúdo barrado pelos triggers. Porém, clientes que consideram HTTP 2xx com zero linhas como sucesso precisam passar a usar o RPC ou verificar `return=representation`: a recusa grava o strike e retorna zero linhas, não uma exceção que desfaria a punição. O app nativo desta entrega usa os recibos explícitos do RPC. O frontend web legado não foi editado neste trabalho.

## Lógica e ações

A ordem real de avaliação é: acesso/autoria → bloqueio existente/limite de tentativas → idade e risco grave → conteúdo sexual → palavrão → pausa de comentários → aceitar.

| Caso | Texto | Restrição | Quem recebe punição |
|---|---|---|---|
| Palavrão normal | Recusado | Strike e, a partir do segundo, pausa de comentários | Remetente |
| Conteúdo sexual sem indício de menor | Recusado | Aviso, sem strike leve | Sem punição acumulada |
| Pergunta de idade seguida de resposta de menor | Resposta recusada | Conversa em quarentena; comunicação do perguntador pausada por 24h para revisão | Perguntador, não quem declarou ser menor |
| Sexualidade/pressão/ameaça com menor explícito ou conhecido | Recusado | Comunicação do remetente pausada por 3 dias; DM em quarentena | Remetente atribuído |
| Caso confirmado por administrador | Continua recusado | Manter, liberar ou banir pela moderação de conta já existente | Conta atribuída pelo caso, após revisão |

Perguntar idade ou responder uma idade isoladamente não prova exploração. A combinação solicitada aplica proteção e revisão, sem banimento automático nem punição da possível vítima. As regras estritas também podem bloquear discussões legítimas com esses termos; a revisão humana resolve a atribuição, liberação e banimento definitivo.

Strikes leves, compartilhados entre tentativas de comentários e DM:

| Strike | Bloqueio de comentário |
|---|---|
| 1 | Aviso; sem bloqueio |
| 2 | 15 minutos |
| 3 | 1 hora |
| 4 | 6 horas |
| 5 | 24 horas |
| 6 ou mais | 3 dias |

Palavrões em DM também são recusados e geram strike leve. A punição leve só pausa comentários: uma DM normal continua disponível. A punição grave pausa novas comunicações (comentário/DM), sem transformar a suspensão temporária em bloqueio de navegação, compra ou uso do restante do app. A quarentena do par permanece até revisão, mesmo depois de expirar a pausa individual.

O servidor reinicia os strikes antes da próxima tentativa quando passaram 14 dias sem violação leve. Não precisa de cron, data do aparelho ou reinício do app. Cada gesto novo tem UUID novo; repetição de uma mesma requisição conserva o resultado e não duplica strike/postagem. O UUID não autoriza nada: autoria vem do JWT. Existe limite de 30 tentativas por minuto por conta; tentativas recusadas por esse limite não geram strikes infinitos.

Os prazos são a política pedida para o AfiliShop. Não são uma reprodução da política oficial do TikTok, que documenta contagem por área/recurso, revisão e expiração dos strikes em 90 dias.

## Detecção de texto e contexto

`private.normalize_social_text` aplica NFKC, minúsculas, remoção de acentos e caracteres de largura zero. `private.match_social_rules` faz uma segunda comparação com substituições comuns (`4→a`, `0→o`, `3→e`, etc.). A representação usada para idades conserva números: `13` não vira letras.

O catálogo de regras `private.social_text_rules` contém padrões versionados para palavrão, expressão sexual, menor, pergunta de idade e pressão/risco. Há limites de palavra para não confundir `computador` com um fragmento proibido; padrões adicionais capturam `p.o.r.r.a`, `s e x o`, caixa/acentos e leetspeak. Comentários públicos passam por todos esses filtros. DM acrescenta expressões contextuais e histórico de idade, ficando mais rigorosa.

Não existe lista universal pública de todos os termos filtrados por todas as plataformas. Esta é uma lista inicial explícita em português com termos comuns em inglês; não promete detectar toda gíria, outro idioma ou evasão. As regras podem ser ajustadas no banco por acesso privilegiado, sem trocar o APK. Fotos, vídeo e áudio de anexos **não** passam por OCR/transcrição/moderação visual nesta implementação de texto.

Pergunta + resposta no chat:

1. Uma mensagem aceita que contenha `quantos anos você/vc/tu tem`, `qual é a sua idade`, `how old are you` ou variações grava perguntador, texto e horário em `private.social_age_context`.
2. A resposta deve vir do outro participante em até 30 minutos e até 6 mensagens intermediárias. Uma nova pergunta atualiza o contexto.
3. `private.declared_minor_age` reconhece `13`, `13 anos`, `tenho 13 anos`, `I am 13`, e idades por extenso de 12 a 17. Valores numéricos de 1 a 17 indicam menor; 18+ não dispararam nos testes. `Produto custa 13 reais` não é declaração de idade.
4. A resposta de menor gera o caso grave, retém a pergunta/resposta em registro restrito, bloqueia o par e não publica a resposta. Apagar a pergunta não apaga o contexto privado.
5. Uma autodeclaração de menor fora dessa troca é lembrada por até 30 dias para detectar posterior pressão ou sexualidade. Também são usados `declared_birth_date` e `age_upper` do sistema de idade que já existe; nenhum campo de idade novo é inventado no perfil.

Em comentários, uma resposta com `parent_id` da mesma publicação pode ser relacionada a uma pergunta de idade. Um número em um comentário sem essa relação não é tratado como resposta de idade. Referências explícitas como `12 anos` em conteúdo sexual também são indício grave, sem exigir pergunta anterior. Pressão com menor explícito é grave tanto em público quanto no DM.

## Bloqueio bilateral

`private.social_pair_locks` guarda o par canônico `user_a < user_b`, independente do ID da conversa. O caso grave grava o bloqueio e atualiza `conversations.moderation_locked=true`, com preview genérico e badges zerados. A coluna não pode ser removida por participantes.

O trigger recusa novas mensagens dos dois lados. Uma política restritiva de SELECT oculta as mensagens da conversa bloqueada; a conversa permanece visível como um shell para comunicar o bloqueio. Políticas de storage recusam novos acessos/URLs assinadas e uploads no diretório `chat-media/<conversa>/...`; triggers também recusam novas curtidas e reações. Excluir e recriar a conversa não remove o bloqueio do par. Exclusão de dados próprios continua pelas rotas existentes.

No Android, `CommunityRepository.observeConversationSafety` acompanha a alteração via Realtime. `ConversationScreen` oculta a timeline, limpa o rascunho e interrompe gravação, além de desabilitar envio/aceitação. Há também leitura ao reabrir/retomar e o fallback de atualização que já existia. Um remetente recebe a recusa imediatamente pelo recibo, sem depender do Realtime.

Dados já baixados não podem ser apagados remotamente. Uma URL assinada que já tenha sido emitida pode funcionar até expirar (o código existente usa 1 hora); as regras bloqueiam novas emissões/acessos autenticados. Nenhuma exclusão destrutiva de todo o histórico é feita como punição.

## Estrutura de dados

| Estrutura | Campos e finalidade |
|---|---|
| `private.social_text_rules` | ID, classe, regex, habilitada |
| `private.social_text_state` | Usuário, strikes, última violação leve, pausa de comentários, pausa grave |
| `private.social_text_attempts` | Autor + UUID, fingerprint, recibo, horário; deduplicação/limite |
| `private.social_age_context` | Conversa, perguntador/pergunta/horário, turnos, menor declarado/horário |
| `private.social_pair_locks` | Par canônico, caso, horário, eventual liberação |
| `private.social_text_violations` | Caso, autor e conta atribuída separados, canal/target/UUID, classe, regra, texto, contexto, ação, prazo, revisão |
| `private.social_text_reviews` | Histórico de decisões humanas: caso, administrador, ação, justificativa, horário |
| `conversations.moderation_locked` | Flag pública aos participantes; sem motivo sensível |

As tabelas privadas têm RLS e nenhum acesso direto para `anon`/`authenticated`. Só os RPCs administrativos autorizados expõem casos graves. O recibo de participante não contém texto bloqueado, idades, perfil da outra pessoa ou evidência. O Android usa mensagens fixas por código, não imprime o erro cru do servidor.

## Funções e envio prontos

A migration contém todas as funções executáveis. O caminho principal, em pseudocódigo fiel:

```text
submit_social_text(kind, target, content, request_id, parent, attachment)
  inserir na tabela existente com autoria auth.uid() e o mesmo request_id
  -> enforce_social_text_safety (BEFORE INSERT/UPDATE)
       validar autor, acesso, alvo e vínculo de resposta
       serializar conversa, UUID e estados dos participantes em ordem
       repetir recibo se UUID já usado; recusar mudança do payload
       resetar strikes vencidos; verificar quarentena, suspensão e rate limit
       classificar texto e contexto
       se grave: registrar caso, restrição individual e bloqueio do par
       se leve: incrementar strike e prazo
       gravar recibo
       se recusado: retornar NULL (a linha não é inserida/editada)
       se aceito: atualizar contexto e retornar NEW
  retornar recibo + ID
```

O trigger retorna NULL para barrar uma linha sem desfazer o registro da violação. Ele roda antes dos triggers legados de notificações/counters: texto recusado nunca chega à outra pessoa. Uma exceção PostgreSQL no mesmo fluxo desfaria também o strike. O wrapper legado `edit_social_text` foi ajustado para retornar `false` quando houver recusa, preservando o registro.

Exemplo de chamada autenticada para comentários:

```json
POST /rest/v1/rpc/submit_social_text
{
  "_kind": "video",
  "_target_id": "<uuid-do-video>",
  "_content": "Meu comentário",
  "_request_id": "<uuid-criado-uma-vez-por-gesto>",
  "_parent_id": null,
  "_attachment_type": null,
  "_attachment_url": null
}
```

Para DM, `_kind="message"` e `_target_id` é o UUID da conversa; produto usa `_kind="product"`. Edição usa `moderated_edit_social_text(_kind,_id,_content,_request_id)`. O RPC de submissão é SECURITY INVOKER e preserva RLS de inserção; o de edição valida autoria/acesso explicitamente e aplica o mesmo trigger. Nenhuma rota direta desprotegida é tentada se faltar o RPC.

Trecho real do Android:

```kotlin
val receipt = interactionRpc<SocialModerationReceipt>(
    "submit_social_text",
    socialTextSubmission("message", conversationId, content,
        attachmentType = attachmentType, attachmentUrl = attachmentUrl),
).requireAccepted()
val id = requireNotNull(receipt.id)
```

`SocialModerationRejected` transporta o recibo recusado. `backendFailureMessage` mostra o aviso correspondente. A atualização otimista de DM é removida ao recusar; o texto proibido não é recolocado automaticamente no rascunho. Uma falha de rede comum preserva o rascunho.

Na seção administrativa **Moderação → Segurança de comentários e mensagens**, os últimos 50 casos graves ficam disponíveis para análise. O diálogo mostra evidência e conta atribuída ao administrador, e pede justificativa de pelo menos 5 caracteres. `admin_review_social_text` permite `uphold`, `release` ou `ban`; ban usa `admin_moderate_user`, já existente. Cada revisão ganha registro próprio; revisar novamente não apaga decisões anteriores.

## Arquivos

| Arquivo/função | Alteração |
|---|---|
| `supabase/migrations/20261008210000_social_text_safety.sql` | Schema, normalização, classificação, contexto, strikes, bloqueio/RLS, RPCs e revisão |
| `data/SocialModeration.kt` | Recibos tipados, mensagens, UUIDs de submissão/edição, modelo de caso |
| `data/AfiliShopRepository.kt` | Comentários e edição/envio legado usam RPC moderado; RPCs administrativos |
| `data/CommunityRepository.kt` | DM/anexos/edição moderados, leitura da mensagem aceita, flag e Realtime de segurança |
| `data/BackendFailure.kt` | Aviso claro sem expor corpo de erro |
| `ui/AfiliShopViewModel.kt` | Métodos de revisão e erro no envio legado |
| `ui/screens/ConversationScreen.kt` | Recusa otimista, bloqueio/limpeza de UI e mensagem genérica |
| `ui/screens/SocialSafetyReview.kt`, `AdminScreen.kt` | Revisão dentro da seção já existente |

## Validação

`supabase/tests/social_text_safety.mjs` executa a migration real em PostgreSQL WASM isolado (PGlite), com fixture das tabelas existentes, incluindo as migrations reais de primeiro envio e políticas de anexos. Não recebe credenciais nem se conecta ao backend. **40 verificações passaram**, incluindo:

- Sete níveis da tabela, ausência de publicação, pausa só de comentários, reset e evasões comuns.
- Recibo idempotente, mudança de payload recusada, proteção de edição direta/legada, limite de tentativas.
- Sexual separado de leve, sexual/pressão com menor, declaração prévia e comentário público grave.
- Pergunta + número/idade por extenso; preço não confundido, adulto aceito, tempo/turnos vencidos e pergunta apagada.
- Bloqueio bilateral de envio/leitura/anexos/reações, flag protegida e recriação que não contorna bloqueio.
- Evidência privada, acesso negado a não administradores/não participantes, liberação, auditoria e banimento após revisão.

Suíte Android: **198 testes, 197 aprovados, 1 teste opcional de snapshot já ausente ignorado**. Os 8 testes novos de recibos/avisos/UUIDs passaram. `lintDebug`: **zero erros**, 88 avisos e 6 hints. `compileDebugAndroidTestKotlin` também passou. A checagem final após o tratamento de erro do envio legado terminou com `BUILD SUCCESSFUL`.

Não há aparelho/emulador conectado nesta sessão. Não executei teste de gestos, Realtime no aparelho, múltiplas conexões de PostgreSQL hospedado ou upload real. Locks existem no SQL, mas o replay local não comprova concorrência do ambiente hospedado. Nenhum APK/build do Codemagic foi solicitado nesta entrega.

Fontes primárias consultadas:

- TikTok, política real: https://support.tiktok.com/en/safety-hc/account-and-user-safety/content-violations-and-bans
- TikTok, DM e faixa etária: https://support.tiktok.com/en/using-tiktok/messaging-and-notifications/direct-message-settings
- PostgreSQL, ordem dos triggers, retorno NULL e rollback: https://www.postgresql.org/docs/current/trigger-definition.html
