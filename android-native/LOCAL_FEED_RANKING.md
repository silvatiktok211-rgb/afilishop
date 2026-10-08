# Ranking local do feed nativo

Implementação na branch `test/android-1-4-24-no-age-gate`. Base anterior: `99717451ff3c36241956804e5870df9e68fa8f4b`. O algoritmo não usa IA, modelo, embeddings, SDK novo, servidor de ranking nem requisição de rede para decidir. A navegação e o desenho das telas permanecem os mesmos. O catálogo continua chegando pela infraestrutura existente; buscar catálogo e decidir a ordem são operações separadas.

## Diagnóstico anterior em 10 linhas

1. `VideoRecommendationEngine.rank()` escolhia a ordem orgânica e preservava posições patrocinadas.
2. SharedPreferences separava evidência por usuário.
3. Palavras comuns e frases, além de hashtags, já alimentavam interesses.
4. Categoria, criador, produto e palavras eram misturados numa única afinidade.
5. Havia sinais negativos, sem separar rejeição de preço e de assunto.
6. Não havia modos explícitos COMPRAR, COMPARAR ou REJEITANDO.
7. Repetição era uma penalidade; não havia uma exclusão de 30 entregas.
8. Diversificação alternava criador/assunto, sem quatro filas e sem transições entre categorias.
9. Qualidade usava likes/comentários/saves/views públicos; não corrigia posição nem usava conclusões locais.
10. `VideoFeedRepository` consultava a ordem personalizada do servidor; a explicação da tela era genérica.

## Arquivos e funções alterados

| Arquivo | Mudança |
|---|---|
| `data/LocalFeedRanker.kt` | Núcleo Kotlin: `record`, `recordWatch`, `expose`, `mode`, `plan`, `affinity`, `acceptedPriceBand`, `pricePenalty`; eventos, memória, parcelas e decisões explicáveis. |
| `data/VideoRecommendationEngine.kt` | Adaptador Android; SharedPreferences por conta, migração dos interesses antigos, catálogo com palavras/frases comuns, sinais e atribuição do clique de afiliado. |
| `data/VideoFeedRepository.kt` | Remove `get_personalized_video_feed`; busca catálogo pela cache/API existente. Produtos usam o DTO existente com campos opcionais de marca/comissão. |
| `model/ApiModels.kt` | `Product.brand` e `Product.commissionRate` opcionais; não cria colunas, migração nem backend. |
| `ui/screens/VideosScreen.kt` | Mede reprodução real, registra feedback antes de concluir o deslize, reordena os próximos itens e mostra o motivo calculado no diálogo existente. |
| `ui/screens/ProductDetailScreen.kt` | Atribui +3 ao vídeo de origem quando o link externo abre com sucesso; não confunde clique com compra confirmada. |
| `data/LocalFeedRankerTest.kt` | Testes das dez regras, limites e sessão sintética. |
| `data/LegacyFeedReplay.kt` (somente testes) | Algoritmo anterior preservado, com SharedPreferences substituído por memória; permite replay dos mesmos eventos sem Android/rede. |

## Memória, sinais e dados reais

Afinidades separadas: categoria, tags, marca e buckets de preço (0–50, 50–100, 100–250, 250–500 e 500+). Atualização `clamp(0.85 * anterior + 0.15 * clamp(sinal, -1, 1), 0, 1)`. A leitura aplica `0.97^dias`, com piso 0.05 após dias sem evento. Tags novas e marcas novas existentes começam em 0.15; metadados ausentes não recebem parcela positiva. Categoria começa em 0.2 quando não existe tela de interesses.

Pesos registrados: compra/link 3.0, carrinho 2.2, abrir produto 1.4, salvar/compartilhar 1.2, like 1.0, assistir 80% 0.8, replay voluntário 0.6, saída entre 1.5s e 50% −0.3, skip rápido −1.0 e final passivo 0.2. O final passivo registra a conclusão +0.8 e o adicional +0.2, contabilizando uma única observação de qualidade. Loops automáticos não criam um replay voluntário.

Cada evento guarda o candidato completo (id, categoria, tags, marca, preço e duração), ação, instante, posição da sessão, ms assistidos, ms até o sinal e fila de origem. Like/save entram quando a ação é confirmada. O tempo até esses sinais inclui a confirmação da ação. Buffering sem reprodução não cria qualidade; dados de idade não entram no ranking.

Skip caro acima do Q75 penaliza preço/tags/marca, sem baixar categoria. Skip de uma tag preserva 75% da penalidade de categoria se outra tag dessa categoria terminou nesta sessão. Q25–Q75 usa os últimos 128 preços positivos. Matriz de transições conta sinais positivos entre categorias distintas.

Persistência: SharedPreferences `afilishop_feed_rank_v3`, chave por conta/guest, compartilhado pelos adaptadores no mesmo processo. Afinidades, transições, qualidade, preços, últimos 30 ids e até 512 eventos sobrevivem ao reinício. A sessão reinicia após 30 minutos sem atividade; a memória durável permanece.

O app não possui carrinho nem confirmação observável de compra. Os eventos existem no núcleo, mas não foram ligados a gestos inexistentes. Marca/comissão ausentes permanecem ausentes; não são inferidas do criador. A API atual não fornece contagem de conclusões: qualidade em produção usa conclusões locais e uma taxa prévia inicial 0.5, atualizada pela categoria. Views públicos alimentam UCB, sem serem tratados como conclusões. A simulação abaixo fornece contagens sintéticas explícitas.

## Adaptações e conflitos do brief

- Duas aberturas na mesma categoria com preços diferentes ativam COMPARAR antes da regra ampla COMPRAR. Três skips consecutivos têm prioridade imediata.
- Duas aberturas que também sejam dois vídeos consecutivos da mesma categoria entram em conflito com a proibição de um terceiro dessa categoria. O limite de repetição vence; a sessão continua COMPARAR e volta à categoria assim que permitido. O teste obrigatório 2 usa aberturas intercaladas; existe um teste adicional para essa combinação conflitante.
- O UCB literal de um item com zero views pode superar qualquer conclusão alta, contrariando o teste 6. Novidade de item sem views locais/públicos tem teto 0.02. A fila explorar considera a metade menos vista do catálogo elegível, preservando espaço para itens novos.
- 70/30 não pode ser representado exatamente em oito vídeos. Com interesses fornecidos, são seis desses interesses e dois populares de outra categoria (75/25), respeitando o limite de duas categorias iguais consecutivas. O app atual não tem tela de interesses, então usa 0.2 e exploração 0.55 nas primeiras dez exposições reais.
- A janela de 30 ids vale para recomendações automáticas. Abrir explicitamente um vídeo por link/perfil preserva o alvo da navegação e informa “Aberto a partir da sua seleção”, mesmo que a pessoa o esteja revendo.
- Categoria e marca iguais ao anterior recebem preferência por alternativa na fila. Se só existe a mesma categoria e não há alternativa após duas entregas, o plano fica mais curto; não fabrica repetições para preenchê-lo.
- Comissão nunca soma pontos. Só desempata diferenças menores que 0.02 e menores ou iguais a 2% da melhor nota, com relevância e penalidade de preço equivalentes.
- Motivos de COMPARAR só aparecem em candidatos da categoria comparada. O motivo de faixa de preço só aparece quando o preço está realmente no intervalo. Tag sem conclusão observada diz “com que você interagiu”; qualidade sem histórico real diz “Vídeo novo; usando a taxa inicial da categoria”. Não há afirmação inventada de conclusão, marca ou preço.

## Pseudocódigo correspondente à implementação

```text
expose(video):
  abrir posição da sessão; persistir id na janela dos últimos 30
  consumir um dos 3 slots de recuperação, se houve rejeição
record(video, ação, métricas):
  registrar sinal fixo e metadados
  atualizar categoria/tag/marca/preço com EMA e decaimento
  proteger categoria de skip caro ou de tag com outra tag concluída
  atualizar preços positivos e transições de categoria
  acumular uma observação de qualidade por final de visualização
  corrigir conclusão positiva por posição: 1, 0.85, 0.72, 0.6
  atualizar modo e reiniciar fase dos slots quando o modo mudar
mode():
  REJEITANDO se há slots pendentes de 3 skips
  COMPARAR se há duas aberturas na mesma categoria com preços distintos sem compra
  COMPRAR se houve abertura/carrinho nos últimos 4 eventos ou duas aberturas da categoria
  caso contrário DESCOBRINDO
plan(catálogo, prefixo já planejado):
  excluir últimos 30 ids; deduplicar; limitar candidatos a 200
  calcular parcelas base uma vez por candidato
  para cada slot do padrão do modo:
    excluir categoria dos 3 skips nos próximos 3 slots de recuperação
    excluir categoria dos dois anteriores iguais
    escolher fila exploit/vizinho/explorar/recuperar
    priorizar categoria, faixa e marca alternativa nos slots de compra
    se a fila esvaziou, usar exploit entre os elegíveis
    aplicar diversidade categoria + marca
    escolher maior nota; comissão só desempata equivalentes próximos
    guardar motivo do maior termo ou contexto de compra/comparação realmente válido
    remover escolhido do plano; nunca marcar um candidato planejado como assistido
```

Padrões: DESCOBRINDO = exploit, exploit, explorar, vizinho, exploit, recuperar; COMPARAR = recuperar, exploit, vizinho, exploit, explorar; COMPRAR = exploit, recuperar, exploit, vizinho, exploit, explorar. REJEITANDO usa explorar/vizinho nos três slots seguintes, excluindo as categorias rejeitadas. Os futuros itens são recalculados após os gestos; o vídeo atual é preservado.

## Sessão sintética reproduzível de oito gestos

Sem logs reais disponíveis. `recordedSyntheticEightGesturesProduceAuditableScores` gera 36 candidatos em casa, beleza e tech, marcas alternativas, preços de beleza R$70, casa R$85–140 e tech R$500. Duração 10s; views 110–220; conclusões sintéticas 80 por candidato. O gesto positivo acontece após 2.5s, a conclusão após 10s, o skip após 500ms. Cada próximo vídeo escolhido é realmente o item que recebe o gesto seguinte. A sequência de ações é fixa; não foi ajustada para provar ganho.

| Gesto | Modo após gesto | Próximo vídeo / fila | Nota | Motivo | Próximo no algoritmo anterior |
|---|---|---|---:|---|---|
| 1. beleza1:WATCH_80 | DESCOBRINDO | beleza2 / EXPLOIT | 0.442426 | Fora do seu habitual, para testar | beleza12 |
| 2. beleza2:QUICK_SKIP | DESCOBRINDO | casa1 / EXPLORAR | 0.419719 | Fora do seu habitual, para testar | beleza12 |
| 3. casa1:PRODUCT_OPEN | COMPRAR | casa3 / EXPLOIT | 0.242961 | Uma opção ainda pouco vista para testar | casa12 |
| 4. casa3:LIKE | COMPRAR | beleza3 / EXPLOIT | 0.137053 | Fora do seu habitual, para testar | casa3 |
| 5. beleza3:QUICK_SKIP | COMPRAR | casa2 / EXPLOIT | 0.495276 | Na faixa de preço que você está vendo | casa3 |
| 6. casa2:PRODUCT_OPEN | COMPARAR | casa4 / RECUPERAR | 0.367787 | Para comparar com o que você abriu | casa12 |
| 7. casa4:AFFILIATE_CLICK | COMPARAR | beleza4 / EXPLOIT | 0.102680 | Fora do seu habitual, para testar | casa12 |
| 8. beleza4:QUICK_SKIP | COMPARAR | casa7 / EXPLOIT | 0.362457 | Para comparar com o que você abriu | casa12 |

Contas explícitas, na ordem **categoria + tags + marca + qualidade + exploração − cansaço − repetição − fora de preço**. Arredondamento a seis casas; os testes usam os números completos.

1. `0.098600 + 0.054450 + 0.021000 + 0.120984 + 0.147392 - 0.000000 - 0.000000 - 0.000000 = 0.442426`
2. `0.068000 + 0.033000 + 0.034650 + 0.130179 + 0.153890 - 0.000000 - 0.000000 - 0.000000 = 0.419719`
3. `0.108800 + 0.061050 + 0.021000 + 0.110455 + 0.141656 - 0.000000 - 0.000000 - 0.200000 = 0.242961`
4. `0.032810 + 0.013283 + 0.038850 + 0.110455 + 0.141656 - 0.000000 - 0.000000 - 0.200000 = 0.137053`
5. `0.143480 + 0.084893 + 0.000000 + 0.119508 + 0.147395 - 0.000000 - 0.000000 - 0.000000 = 0.495276`
6. `0.172958 + 0.105159 + 0.050453 + 0.102676 + 0.136542 - 0.000000 - 0.000000 - 0.200000 = 0.367787`
7. `0.000000 + 0.000000 + 0.063885 + 0.102254 + 0.136542 - 0.000000 - 0.000000 - 0.200000 = 0.102680`
8. `0.198014 + 0.122385 + 0.033302 + 0.084767 + 0.123989 - 0.000000 - 0.000000 - 0.200000 = 0.362457`

## Métricas antes/depois no mesmo replay

Os oito eventos acima são aplicados ao núcleo novo e à cópia executável do algoritmo anterior. Os gestos observados são fixos; portanto suas taxas não podem mudar sem inventar uma reação do usuário. Cada algoritmo prevê o próximo candidato após cada evento. Essas previsões do algoritmo anterior não são tratadas como vídeos realmente assistidos.

| Métrica dos eventos fixos | Antes | Depois |
|---|---:|---:|
| Skip rápido | 3/8 = 37.5% | 3/8 = 37.5% |
| Conclusão | 1/8 = 12.5% | 1/8 = 12.5% |
| Aberturas de produto por 10 vídeos | 2.5 | 2.5 |
| Cliques de afiliado por 10 vídeos | 1.25 | 1.25 |
| Janelas de 3 categorias iguais nos vídeos observados | 0 | 0 |
| Modo corresponde às regras | Não havia modo explícito | 8/8 |

Nas oito **previsões** de próximo item, a categoria casa aparece seis vezes seguidas no baseline, formando quatro janelas sobrepostas de três. O novo núcleo tem zero dessas janelas. Isso é uma comparação das decisões sobre o mesmo histórico; não comprova melhora de retenção, skip ou conversão.

## Testes obrigatórios e resultado

| Regra | Teste | Resultado |
|---|---|---|
| 1 | Três skips em tech; três próximos slots excluem tech | Passou |
| 2 | Duas aberturas de casa com preços distintos; próxima alternativa de marca | Passou, com aberturas intercaladas; conflito consecutivo coberto separadamente |
| 3 | Sérum concluído protege categoria contra skip em perfume | Passou, verifica a atualização numérica exata |
| 4 | Id não retorna nas próximas 30 entregas | Passou |
| 5 | Nunca três categorias iguais; em compra também no máximo duas | Passou, incluindo catálogo esgotado |
| 6 | Zero views não supera conclusão alta com mesma afinidade | Passou |
| 7 | Comissão irrelevante não muda ordem; desempate equivalente funciona | Passou |
| 8 | Recriar núcleo lendo arquivo local restaura memória e ids | Passou |
| 9 | Termo vencedor bate com motivo; sem marca/conclusão inventada | Passou |
| 10 | Núcleo/adaptador sem cliente de rede/modelo; RPC de ranking removida | Passou |

Adicionais: preço versus categoria e piso diário; correção de posição sem duplicar conclusão; começo frio; conflito entre duas aberturas consecutivas e diversidade; fim do bônus após dez exposições e pesos exatos; metadados ausentes; replay de oito gestos com soma de cada parcela. O arquivo de baseline anterior é exclusivo dos testes e não entra no APK.

Validação: `testDebugUnitTest` e `lintDebug`, compilando Kotlin e Java do Android. Nenhum teste de interface em aparelho/emulador foi executado. Nenhum build novo foi iniciado no Codemagic. As correções de banco para exclusão individual de mensagens e a validação autenticada do like no backend Lovable continuam fora do acesso disponível nesta sessão.

Resultado final: 155 testes; 154 passaram; 1 teste condicional existente foi pulado por falta do snapshot opcional. Os 17 testes de ranking passaram. `lintDebug` terminou sem erros; há avisos de análise estática. `BUILD SUCCESSFUL`.
