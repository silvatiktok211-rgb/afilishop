# AfiliShop Originality Engine — piloto 1 (observação)

Integração isolada das implementações oficiais Meta ThreatExchange. Não instala dependências no APK, não faz rede, não ativa cron, não muda banco, feed, publicação ou moderação. Não há API pública. Nenhum resultado significa violação de direitos autorais ou prova de autoria.

## Dependências e licença

- https://github.com/meta/ThreatExchange (BSD; conservar LICENSE e avisos de terceiros).
- TMK+PDQF: revisão fixada `6f969578753cb3b772f2cf0005584d7c90beac16`, compilação C++14 com make no servidor Linux, FFmpeg e FFprobe instalados.
- vPDQ: binding Python oficial `vpdq==0.2.5`. Usar Python 3.11+ em venv, conferir disponibilidade de wheels e bibliotecas FFmpeg no ambiente escolhido.
- Antes de ativar, verificar licenças de dependências transitivas/FFmpeg, executar testes do upstream e fixar a imagem de runtime e seus hashes. Nenhuma dependência foi instalada ou compilada nesta alteração.

Preparação manual, somente após aprovação de infraestrutura:
```sh
git clone https://github.com/meta/ThreatExchange.git
git -C ThreatExchange checkout --detach 6f969578753cb3b772f2cf0005584d7c90beac16
make -C ThreatExchange/tmk/cpp
python3 -m venv .venv
. .venv/bin/activate
pip install -r requirements.txt
```

## Experimento local controlado

```sh
python -m unittest -v test_originality
timeout 240s python originality.py --tmk-bin /opt/ThreatExchange/tmk/cpp hash ./a.mp4 ./a-signatures
timeout 240s python originality.py --tmk-bin /opt/ThreatExchange/tmk/cpp hash ./b.mp4 ./b-signatures
timeout 60s python originality.py --tmk-bin /opt/ThreatExchange/tmk/cpp compare ./a-signatures ./b-signatures
```

Usar apenas vídeos de teste autorizados. O CLI chama os algoritmos reais Meta, mas a cobertura vPDQ é um comparador inicial próprio, inspirado nos limites de qualidade/distância documentados (50/31), sem alinhamento temporal ou classificação automática. TMK retorna os dois escores oficiais. Sem assinatura/erro = desconhecido, nunca original. O CLI não verifica a procedência da instalação TMK; cabe ao operador instalar e validar a revisão declarada. Os dois algoritmos são complementares, não são busca global de TikTok, Instagram ou YouTube.

## Integração posterior com o sistema existente

1. A publicação continua por seu fluxo atual, inclusive moderação de vídeo e limite de 40 MiB.
2. Somente após aprovação, um job privado por ID de vídeo + SHA-256 autorizado lê o objeto imutável no storage existente (R2 ou caminho aprovado no Supabase). Não confiar em URL fornecida pelo cliente.
3. Worker Linux separado, isolado em container sem rede durante decodificação, com usuário não-root, limites de CPU/RAM/disco/tempo e FFmpeg atualizado. CLI piloto não é sandbox: NÃO expor a uploads não confiáveis antes dessa proteção. Limites iniciais 40 MiB, 600s e 4096 pixels por eixo; fora do perfil = não avaliado. Usar MP4 normalizado, restringir protocolos/demuxers e evitar referências externas.
4. Salvar assinaturas privadas e versão, comparar apenas catálogo autorizado; indexação eficiente (FAISS ou equivalente) em etapa seguinte. Excluir assinaturas ao excluir publicação, conforme política de retenção; evitar armazenar cópia permanente do vídeo.
5. Android e site recebem somente estado permitido pelo servidor futuramente; nunca chaves de storage ou assinaturas de outros usuários. Metadados do arquivo original são outra fase, antes de transcodificar.
6. Banco Lovable/Supabase e moderação permanecem sem alterações. Migração, fila idempotente, controle de acesso, worker em produção, integração com Android/site e classificação exigem implementação e testes separados.
7. Começar com modo observação. Medir falsos positivos em vídeos independentes, reencodificados, recortados, com marcas d'água e cenas estáticas. Revisão humana e contestação antes de qualquer penalidade.

O software é gratuito; processamento e armazenamento podem gerar custo de infraestrutura. Não envia vídeos a serviços da Meta.
