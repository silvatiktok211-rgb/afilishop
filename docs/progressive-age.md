# Afilishop — verificação progressiva de idade

Implementação para o banco ORIGINAL `mdfmqslxlpwjczleyfjn` e o verificador Didit existente. Nenhuma chamada a modelo de IA é adicionada ao motor de suspeita. SQL, expressões regulares e regras com pesos controlam as decisões. Selfie e documento continuam no fluxo Didit já configurado; o plano desse provedor continua separado deste motor.

Correção integrada em `build/afilishop-2026-10-09-unificado` (Android e servidor) e `main` (site e servidor). O APK tem `versionCode 45`, mantendo `versionName 1.4.24` e o workflow `afilishop-preview-1-4-24`.

A versão instalada usava o gate antigo de 18+ e o backend não tinha o contrato progressivo. Além disso, os SQL 1–9 foram instalados com `enabled=false`. Ambos os caminhos precisam ser atualizados: somente gerar um APK não publica o servidor do site.

Para quem já executou SQL 1–9, execute `supabase/sql/progressive_age_observation_upgrade.sql` (SQL 10). Ele acrescenta a observação mínima e permanece com a política desligada. Depois de publicar e testar o backend e instalar o APK correto, ative com `select age_guard.set_enabled(true);`. Se houver documentos antigos de adolescentes ainda sem data confirmada, o bloqueio `legacy_documents_need_reconciliation` exige importar a decisão existente pelo painel `/admin/idade`, sem abrir nova sessão paga.

## O que já foi entregue e o que precisa ser aplicado

- Correção independente do campo Android salva no commit `9f8e2c87c4745c9e304b9b413e2fadbd74d1338e`, branch `feat/didit-webhook-1.4.24-vc44`: texto escuro sobre fundo branco, fonte normal, exibição `15/08/1997`, validação real do calendário. O banco recebe `1997-08-15` apenas no envio.
- Sistema progressivo: SQL, backend Didit, tela obrigatória web, integração Android, denúncias, painel de moderação e testes. Deve ser instalado/publicado antes de ativar a política.
- Nenhuma alteração foi executada no banco de produção. Nenhum APK novo foi gerado. A compilação completa do site não foi concluída: a rede do ambiente bloqueou a instalação das dependências npm. Os testes do motor passaram; a validação integrada no projeto continua necessária.
- SQL não instala telas, fontes, componentes React ou código Android. Cole o SQL no editor de SQL; aplique os demais arquivos no editor de código/GitHub e publique o backend. Isso não exige pedir mudanças à IA do Lovable.

## Estrutura de dados

Reutilizamos `public.account_age_assurance`, vinculada a `auth.users`. Não criamos outra tabela de login e não substituímos o banco.

| Campo | Tipo | Função |
|---|---|---|
| `user_id` | uuid | Chave da conta autenticada |
| `declared_birth_date` | date | Data declarada, protegida pela imutabilidade existente |
| `date_of_birth` | date gerada | Alias da data declarada para compatibilidade com a especificação |
| `age` | integer | Cache de idade; atualiza na consulta de estado e na manutenção |
| `verified_birth_date` | date | Data confirmada por documento; tem precedência nos cálculos |
| `age_verification_status` | text | `pending_birth_date`, `self_declared`, `under_review`, `document_verified`, `banned_underage` |
| `suspicion_score` | integer | Resultado recalculado das regras ativas |
| `age_verified_at` | timestamptz | Momento da confirmação por documento |
| `last_suspicion_check` | timestamptz | Último cálculo da pontuação |
| `verification_requested_at` | timestamptz | Momento da abertura da revisão |
| `ban_reason` | text | `declared_under13` ou `document_confirmed_under13` |

A idade não fica congelada na data de cadastro. As permissões calculam os anos completos a partir da data de nascimento a cada decisão. O cache é apenas conveniência. Datas futuras, impossíveis ou mais antigas que o limite existente de 125 anos são rejeitadas. O cálculo do PostgreSQL considera o aniversário de 29/02 em 01/03 nos anos sem 29/02; os testes registram essa convenção.

Contas antigas já verificadas que ainda não declararam nascimento continuam em `pending_birth_date`, com acesso suspenso até preencher a data. A data e o momento da verificação documental são preservados; ao declarar o nascimento, a aprovação documental é recuperada sem novo KYC.

O campo antigo `status` continua existindo para os clientes antigos. O novo cliente exige o contrato progressivo ativo. Quando desativado ou indisponível, informa falha de configuração e não solicita documento. Não use o antigo `verified_18_plus` para liberar recursos após a ativação: consulte as novas capacidades.

No schema privado `age_guard`:

| Tabela | Uso |
|---|---|
| `policy` | Ativação, limiar 70, limite de sinais fracos, prazo de revisão, observação mínima de 7 dias, 3 dias ativos e versão |
| `usage_days` | Um registro por conta e dia de uso autenticado, com data/hora do servidor; inacessível ao cliente |
| `rules` | Pesos atuais, limites, acertos e falsos positivos |
| `signals` | Evidências por conta, regra e fonte; sem multiplicação por repetição |
| `reviews` | Solicitações com fotografia dos pesos usados na decisão |
| `attempts` | Tentativas de KYC, sessão vinculada, resultado e controle de frequência |
| `reports` | Denúncias pendentes, confirmadas ou descartadas pela moderação |
| `appeals` | Contestações e decisões da equipe |
| `feedback` | Um resultado de aprendizado por conta, sem duplicação de webhook |
| `weight_history` | Histórico de alterações dos pesos |
| `events` | Histórico operacional resumido |
| `verified_identities` | HMAC opcional para identificar reutilização do mesmo documento |

Essas tabelas não são expostas diretamente ao aplicativo. RLS está habilitada, os clientes não têm permissões e as operações públicas usam funções com verificações explícitas de autenticação. Não adicione `age_guard` aos schemas expostos na API.

## Fluxo desde o login

1. Google ou e-mail/senha autenticam a conta pelo sistema existente.
2. O cliente consulta `progressive_age_snapshot()`. Sem data de nascimento, mostra a tela obrigatória. Não oferece pular, modo de leitura nem retorno pelo botão Voltar. Sair da conta continua disponível.
3. O usuário digita `15/08/1997`. A interface usa texto escuro, peso normal e barras no formato brasileiro. O envio converte para ISO e chama `progressive_declare_birth_date`.
4. O servidor valida o calendário e a data, preserva a imutabilidade e calcula os anos completos. Abaixo de 13: `banned_underage`, acesso negado. A partir de 13: `self_declared`, sem selfie/documento obrigatório.
5. Bio, nome público, nome de usuário e legenda/descrição passam por regras determinísticas quando são alterados. Atualizações de contadores de visualização não repetem a análise.
6. Denúncias entram na fila. Só uma denúncia confirmada por um moderador autorizado vira sinal de risco. Várias denúncias não multiplicam os pontos.
7. Após pelo menos sete dias desde o primeiro uso observado e uso em três dias distintos, ao atingir o limiar com evidências fortes independentes, o servidor abre uma única revisão, salva a pontuação e os pesos e muda para `under_review`.
8. O aplicativo mostra o pedido de revisão. A sessão paga de selfie/documento só é criada quando o usuário toca em verificar e o servidor autoriza a tentativa. No Android, a atualização em primeiro plano consulta o estado a cada 30 segundos; o servidor bloqueia as operações imediatamente, mesmo antes da tela atualizar.
9. O resultado válido do Didit chega ao webhook autenticado, vinculado à sessão criada para aquela conta. O banco atualiza o resultado de forma transacional.

| Estado | Navegar | Interagir/publicar/chat normal | Live, monetização, carteira/comercial |
|---|---|---|---|
| Sem nascimento | Não | Não | Não |
| Declarado, 13–17 | Sim | Sim | Não |
| Declarado, 18+ | Sim | Sim | Sim, respeitando os requisitos comerciais já existentes |
| Em revisão | Somente leitura quando a idade mínima declarada permite | Suspenso | Suspenso |
| Documento aprovado, 13–17 | Sim | Sim | Não |
| Documento aprovado, 18+ | Sim | Sim | Sim, respeitando as demais regras do produto |
| Abaixo de 13 | Não | Não | Não |

Confirmar 13 anos ou mais não transforma um adolescente em adulto. A liberação após documento respeita a faixa etária, além de pagamento, seguidores, permissões comerciais e demais condições que já existiam.

O dono conserva a exceção de suspeita/novo KYC quando possui `admin` na tabela protegida `user_roles`. `profiles.is_admin`, nome, e-mail e `user_metadata` não concedem a exceção. A exceção não dispensa nascimento nem permite usar uma conta comprovadamente abaixo de 13.

## Pontuação e disparo

Os pesos sugeridos foram ajustados para reduzir pedidos injustificados. Escola, horários e abertura de um recurso 18+ não demonstram idade abaixo de 13.

| Regra | Peso inicial | Máximo | Condição |
|---|---:|---:|---|
| `confirmed_report` | 40 | 50 | Evidência de denúncia examinada e confirmada pela equipe |
| `explicit_under13` | 35 | 45 | Declaração direta em primeira pessoa, como “tenho 12 anos” |
| `username_birth_year` | 10 | 10 | Ano compatível com idade definitivamente abaixo de 13 |
| `school_context` | 5 | 5 | Contexto escolar, tratado como fraco |
| `new_account_context` | 5 | 5 | Contexto escolar em conta criada há menos de 7 dias |
| `confirmed_minor_interactions` | 5 | 5 | Três ou mais vínculos com contas de idade abaixo de 13 confirmada por documento |
| `restricted18_attempt` | 0 | 0 | Não usado como prova de idade |
| `school_hours` | 0 | 0 | Desativado: horário não prova idade e exige rastreamento adicional |
| `little_adult_activity` | 0 | 0 | Desativado: ausência de comportamento adulto não prova idade |

Cada regra pontua uma vez por conta, independentemente do número de vídeos/fontes. Sinais contextuais somam no máximo 30. Sem dois tipos de evidência forte, a pontuação é limitada a 69. Assim, chegar a 70 significa que o critério de evidência independente foi satisfeito. Por exemplo: denúncia confirmada 40 + idade explícita 35 = 75; a revisão automática ainda depende dos sete dias de observação e três dias de uso. Tempo de conta sozinho e consultas do backend não contam como uso autenticado. Dez denúncias confirmadas continuam valendo 40.

As expressões não transformam “6º ano”, “ensino fundamental” ou “faço 13 esse ano” em prova automática de idade. Professores e pais podem escrever sobre escola. Citações, terceiros, hipóteses, negação e “anos de experiência” são ignorados pelo detector de declaração explícita. Um ano de nascimento só é forte quando até uma pessoa nascida em 1º de janeiro desse ano ainda tem menos de 13; anos com aniversário ambíguo não recebem esse sinal forte.

`age_guard.recompute(user)` calcula o total, atualiza `last_suspicion_check` e abre a revisão. `age_guard.signal` registra/retira evidência e chama o cálculo. O cliente não recebe uma função para enviar pontos arbitrários. Os sinais expiram em 30 dias; uma revisão já aberta não desaparece apenas porque o texto foi apagado ou o prazo passou.

## Integração Didit

A rota `/api/mobile/didit/session` autentica o usuário, reserva a tentativa, cria a sessão no workflow existente, valida a resposta e vincula sessão → tentativa → revisão → conta. O token do SDK não é salvo no banco. No navegador, usa a URL hospedada validada do provedor; no Android, continua usando `DiditSdk.startVerification`.

O webhook existente continua verificando assinatura, autenticidade, idade da mensagem e idempotência. `apply_didit_age_assurance` mantém a assinatura pública anterior e envolve o procedimento legado com a atualização progressiva na mesma transação. O resultado do callback do SDK não libera a conta; o aplicativo consulta o resultado confirmado no servidor.

- `Approved` com data confirmada e idade ≥13: `document_verified`, pontuação zero, data de confirmação e liberação das capacidades compatíveis com a idade.
- `Approved` com idade <13: `banned_underage`, razão registrada, acesso negado.
- Selfie/documento ilegível, `Declined`, abandono, recusa ou expiração: permanece em revisão, com possibilidade de nova tentativa ou contestação. Uma rejeição de identidade não é prova de idade abaixo de 13.
- Evento duplicado, tentativa superada ou resultado atrasado não pode desfazer uma decisão progressiva concluída. Uma aprovação válida posterior de uma tentativa ainda correspondente à revisão aberta pode resolver uma rejeição anterior.
- Limite de três criações de tentativa por 24 horas. Tentativa em andamento tem uma reserva de 15 minutos. Cancelamento autenticado pelo Android libera a reserva para nova tentativa, sem alterar idade, pontuação ou permissões. Falha técnica antes de abrir o SDK pode exigir esperar a reserva expirar.

O código anterior tratava a presença de qualquer `didit:` antigo como resultado da tentativa atual. O novo fluxo acompanha a revisão atual e as permissões confirmadas pelo servidor.

## Histórico antigo e aprendizado

Antes de ativar, abra `/admin/idade` e use **Importar verificações antigas**, em lotes de até 20. O backend consulta decisões existentes; não inicia um novo KYC. Só importa decisões `Approved` com uma única data de nascimento aprovada. Resultados ausentes, contraditórios ou inválidos exigem análise. Repita até não haver sessões a examinar.

Esse passo evita pedir verificação novamente a usuários já aprovados e recupera a data real que o esquema antigo não armazenava. A ativação recusa registros antigos ambíguos que estavam `restricted_under_18` por aprovação Didit, pois esse estado anterior não distinguia com segurança menores de 13 de adolescentes.

O aprendizado usa apenas a data de um documento aprovado. Uma aprovação ≥13 é um falso positivo da suspeita; uma aprovação <13 é um acerto. Recusa, denúncia, erro técnico, data autodeclarada e decisão sem prova não treinam os pesos. Há um resultado por conta, idempotente por revisão.

Após pelo menos 20 resultados independentes, uma regra forte com pelo menos 95% de acertos na amostra revisada pode ganhar 5 pontos por grupo de 20 acertos, até o limite. Quando a proporção cai, volta ao peso inicial. O histórico registra cada alteração. Essa proporção descreve as contas revisadas; não garante precisão de 95% em toda a população. Aumento automático a cada denúncia/banimento autodeclarado criaria um ciclo de falsos positivos e foi evitado.

## Recusa, contas novas, vencimento e contestação

- Recusa/cancelamento mantém `under_review`. O usuário pode navegar quando `read_allowed=true`; interações e funções sensíveis continuam suspensas.
- Revisão expira após 72 horas. Isso não bane a conta nem concede acesso. Nova tentativa renova o prazo da mesma revisão. Expiração da sessão também não prova idade.
- A idade confirmada por documento não precisa ser “reaprendida” diariamente: a data é estável e a idade aumenta. Revalidações comerciais de identidade devem manter suas regras próprias.
- Data declarada não pode ser editada repetidamente para atravessar a barreira de 13. Uma data errada usa a contestação; um moderador pode autorizar documento e o nascimento verificado passa a comandar a idade, sem apagar o histórico declarado.
- `/admin/idade` permite confirmar/descartar denúncia, examinar contestações, autorizar KYC de contestação e encerrar uma suspeita infundada. Encerrar suspeita volta para `self_declared`, não inventa `document_verified`.
- Nova conta não herda acesso confirmado de outra conta. Quando configurado `AGE_IDENTITY_HMAC_SECRET` com pelo menos 32 caracteres, um HMAC do documento aprovado identifica reutilização sem guardar o número em claro. Reutilização é auditada; não é, sozinha, prova de idade. Data confirmada <13 bloqueia cada conta que a apresentar.
- Sem documento, IP ou aparelho não identificam com certeza uma pessoa. Não usamos banimento automático por IP/dispositivo compartilhado. Não é possível garantir detecção de toda conta nova que mente a idade sem coleta adicional; o sistema progressivo trabalha com evidência.
- O bloqueio se aplica à conta e às capacidades autenticadas. Conteúdo já público e disponível anonimamente não pode ser tornado inacessível a uma pessoa desconhecida apenas por essa política.

## Aplicação manual, em ordem

1. Use exclusivamente o banco `mdfmqslxlpwjczleyfjn`. Verifique que `account_age_assurance` e `didit_verification_sessions` existem. No seu projeto, esses pré-requisitos já foram instalados.
2. Copie **todo** `supabase/sql/progressive_age_assurance.sql` no editor SQL e execute. A transação instala com `enabled=false`, sem trocar o banco ou ativar o fluxo para clientes antigos. Não cole arquivos TypeScript/Kotlin no SQL.
3. Aplique os arquivos da branch progressiva no código do site/backend e no projeto Android. Publique as rotas atualizadas. Não altere `.lovable/` nem as URLs do backend original.
4. Antes da ativação, use o painel `/admin/idade` para importar resultados antigos. Não use uma data digitada manualmente como se fosse data aprovada pelo provedor.
5. Gere e teste o APK dessa branch. Para distribuição no Google Play, incremente o `versionCode` conforme a versão já publicada e ajuste o workflow correspondente. Os arquivos entregues não geram um APK automaticamente.
6. Teste os cenários abaixo no ambiente do projeto. Os clientes novos devem reconhecer o contrato; o sinalizador continua desligado até estarem publicados.
7. No editor SQL, ative:

```sql
select age_guard.set_enabled(true);
select enabled, threshold, weak_cap, version from age_guard.policy;
```

8. Configure `PROGRESSIVE_AGE_REQUIRED=true` no backend após a ativação. Os controles de acesso existentes também ficam estritos. O endpoint de sessão paga já exige a política ativa independentemente dessa variável. `DIDIT_CALLBACK_URL` é opcional; o padrão é o site original. Não coloque `DIDIT_API_KEY`, a chave de serviço ou o segredo HMAC no APK, no navegador ou no SQL público.

Não reexecute o SQL antigo `didit_age_assurance.sql` depois de instalar o progressivo: ele redefine a função pública do webhook. Os arquivos antigos permanecem no repositório para pré-requisitos e testes.

Desativar a política com `select age_guard.set_enabled(false);` suspende o novo fluxo e bloqueia novas sessões pagas no endpoint atualizado. Não retoma KYC obrigatório para todos. Não apague as tabelas para voltar uma publicação.

Manutenção diária, pelo editor/agenda do banco:

```sql
select age_guard.maintenance();
```

Se o Cron já estiver habilitado no projeto, pode agendar a função privada com o usuário do banco:

```sql
select cron.schedule('afilishop-age-maintenance', '15 3 * * *',
                     'select age_guard.maintenance();');
```

A manutenção atualiza idades/pontuações, remove sinais muito antigos e limita a retenção operacional de eventos/denúncias encerradas/HMAC a 90 dias. Revisões e estatísticas mantêm o histórico de decisões. Ajuste a retenção ao processo real do produto.

## RPCs e extensão do sistema

| RPC | Chamador | Objetivo |
|---|---|---|
| `progressive_age_snapshot()` | Autenticado | Estado da própria conta e capacidades |
| `progressive_declare_birth_date(date)` | Autenticado | Declaração inicial imutável |
| `report_underage_account(uuid,text)` | Autenticado elegível | Denúncia pendente; sem pontos diretos |
| `appeal_age_decision(text)` | Autenticado | Contestação, inclusive de conta bloqueada |
| `cancel_progressive_age_attempt(uuid)` | Dono da revisão | Cancelar reserva sem liberar acesso |
| `social_features_allowed(uuid)` | Própria conta/backend | Capacidade social |
| `adult_features_allowed(uuid)` | Própria conta/backend | Capacidade 18+ |
| `reserve_progressive_age_attempt(uuid)` | Serviço | Reserva e controle de frequência |
| `bind_progressive_age_session(uuid,uuid)` | Serviço | Vinculação de sessão |
| `apply_didit_age_assurance(uuid,text,date,uuid)` | Serviço | Resultado validado pelo webhook |
| `moderate_age_report(uuid,boolean)` | Serviço após autenticação de moderador | Confirmar/descartar evidência |
| `record_age_signal(uuid,text,text,boolean)` | Serviço | Sinais contextuais confiáveis externos |
| `dismiss_age_review(uuid,text)` | Serviço/moderador | Descartar suspeita, sem confirmar idade |
| `resolve_age_appeal(uuid,boolean,text)` | Serviço/moderador | Autorizar nova prova ou manter decisão |

Adicionar um novo recurso que usa credencial de serviço exige verificar a capacidade do usuário antes da operação. A credencial de serviço ignora RLS; ela não transforma um usuário comum em administrador. As operações já integradas e as tabelas cobertas estão no SQL. Novas tabelas/endpoints futuros precisam entrar no mesmo controle.

## Mensagens de interface

| Etapa | Mensagem |
|---|---|
| Sem data | “Qual é sua data de nascimento? Precisamos dela para oferecer uma experiência adequada à sua idade.” |
| Declaração aceita | “Data registrada. Você já pode usar o Afilishop. Algumas funções exigem 18 anos.” |
| Revisão | “Precisamos confirmar sua idade. Algumas ações ficam suspensas até concluir a verificação.” |
| Documento aprovado | “Idade confirmada. Os recursos permitidos para sua faixa etária estão liberados.” |
| Abaixo de 13 | “O Afilishop exige pelo menos 13 anos. Esta conta não pode usar o aplicativo. Se houver um erro, solicite uma revisão.” |
| Cancelamento | “Verificação cancelada. Você pode tentar novamente quando quiser.” |
| Falha de conexão | “Não foi possível confirmar o acesso da conta. Confira sua conexão e tente novamente.” |
| Data inválida | “Informe uma data de nascimento válida.” |
| Recurso 18+ | “Este recurso está disponível apenas para pessoas com 18 anos ou mais.” |

As interfaces permitem sair, tentar novamente e contestar uma decisão. O modo somente leitura não é oferecido para nascimento pendente ou conta abaixo de 13.

## Validação

Testes realizados: 27 verificações de comportamento no PostgreSQL via PGlite, 19 testes TypeScript e 8 testes Kotlin/JUnit do modelo progressivo. Incluem aniversário de 13, bissexto, nascimento imutável, adolescência, sinais duplicados, limite de 69 com evidência insuficiente, RLS, privilégios de serviço, aprovação/rejeição/expiração, webhook duplicado, manutenção da aprovação, denúncias, dono/admin e calibração com falsos positivos. A análise sintática dos arquivos TypeScript também passou. Isso não substitui um APK completo nem um teste real do SDK e webhook no seu projeto.

No checkout completo:

```sh
npm install
npm test
npm run test:age-db
```

No projeto Android completo, execute o teste `com.afilishop.app.model.ProgressiveAgeTest` pelo Gradle/Android Studio, além do build e dos testes existentes do feed. A correção anterior do feed foi preservada; a política não filtra o feed pela idade do autor nem usa o estado do dono como classificação dos vídeos.

Antes de ativar em produção, faça login Google e e-mail, declare nascimento, confirme leitura/interação 13–17 e 18+, teste nascimento abaixo de 13, gere suspeita por fontes confiáveis, cancele e retome KYC, confirme um documento adulto e um adolescente, teste rejeição/expiração, contestação e recebimento duplicado do webhook. Os resultados devem seguir a tabela de capacidades acima.

Referências de integração: https://supabase.com/docs/guides/database/postgres/row-level-security ; https://docs.didit.me/reference/create-session ; https://docs.didit.me/integration/webhooks . O código aceita as variantes `url`, `verification_url` e `session_url` somente em HTTPS e domínio do provedor.

