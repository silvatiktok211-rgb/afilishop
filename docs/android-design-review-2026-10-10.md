# AfiliShop — aplicação do visual aprovado

Base: `2180c057712ada7a97fe7cf65e1b4816aa314f28`.
Branch de teste: `build/afilishop-2026-10-09-unificado`.
Workflow Codemagic: `afilishop-preview-1-4-24`.

## Sistema visual

- Fundo preto/grafite, superfícies #111318 e #191C21, contornos suaves e laranja #FF6A00.
- Tipografia Inter local nas telas gerais, pesos normal/médio/semibold. As fontes próprias de perfil/chat e as personalizações desbloqueadas continuam disponíveis.
- Componentes compartilhados `AfiliButton`, `AfiliOutlinedButton`, `AfiliCard` e `AfiliTextField`: botões proporcionais, campos com contraste explícito e cantos consistentes. Import aliases preservam as assinaturas usadas pelas telas.
- Barra inferior com cinco destinos, ícones simples, seleção acessível, área de toque e altura que acompanha o tamanho do texto. Retiradas as animações de salto e camadas sobrepostas do botão central.
- Tema escuro como padrão quando ainda não existe preferência salva. Preferências explícitas de aparência continuam sendo respeitadas pela raiz do aplicativo.

## Cobertura dos 12 conjuntos de prévias

| Conjunto | Aplicação no código real |
| --- | --- |
| 01. Entrada e conta | Login, cadastro e recuperação recebem os controles e tipografia comuns. Arte local do astronauta e saudação adaptativa preservadas. Nova senha tem rolagem, teclado, largura máxima e mostrar/ocultar senha. |
| 02. Descobrir e comprar | Home, exploração, favoritos, produto e loja usam os cartões/controles comuns. Nome da marca sem caixa alta forçada. Loja reúne capa, identidade e grade adaptativa em uma única rolagem. |
| 03. Vídeos | Feed, comentários, salvos, ações e compartilhamento recebem tipografia, superfícies e controles coerentes, mantendo os contratos de reprodução e interação. |
| 04. Captura e publicação | Câmera e captura de qualidade já existentes são preservadas; revisão, álbum, recorte e formulário de publicação recebem o estilo comum. Zoom continua limitado às capacidades do dispositivo. |
| 05. Perfil e personalização | Ações de editar/compartilhar mais discretas, @ removido abaixo do nome, toque mínimo de 48 dp, câmera discreta na edição, acesso a visitas com contorno. Molduras e histórico continuam ligados às contas reais. |
| 06. Pessoas | Perfil público, seguidores/seguindo e busca recebem o padrão comum; preservados nomes, biografias, fotos circulares, estados de seguir e acesso à conversa. |
| 07. Mensagens e avisos | Caixa de entrada, nova conversa e notificações recebem a paleta e os controles. Balões enviados em laranja com texto escuro legível; recebidos em grafite; cantos orientados por remetente. Compositor, envio, tentativas e exclusão continuam usando as ações existentes. |
| 08. Lives | Descoberta em grade adaptativa com capas reais, preparação em painel, transmissão com área de vídeo dimensionada e textos voltados ao usuário. Entrar/sair/encerrar e presentes mantêm as chamadas existentes. |
| 09. Criadores | Área do criador, analytics, carteira e pontos recebem cartões, pesos e campos padronizados. Métricas da carteira dividem a largura e cálculos são memorizados. Pontos têm resumo e histórico mais claros. |
| 10. Conta e VIP | Conta comercial, planos, assistente e impulsionamento usam os mesmos controles, cantos, tipografia e superfícies; preços, permissões e ações vêm dos contratos existentes. |
| 11. Configurações | Configurações, editar perfil, segurança, privacidade, entrada nas lives e termos herdam a paleta completa. Removidas paletas parciais que deixavam containers com cores padrão do Material. |
| 12. Administração | Visão geral, usuários, moderação e catálogo recebem o padrão de cartões, botões, campos e títulos, com ações e permissões existentes. |

As imagens são propostas visuais. Nomes, valores, contagens, imagens de produtos e opções ilustrativas foram adaptados aos dados e recursos reais do aplicativo. A carteira continua representando moedas/pontos, slots e plano; não foi criado um saldo bancário fictício ou uma ação de saque sem contrato de servidor. Não foram criadas pessoas nem interações artificiais.

## Verificação realizada

- 204 arquivos Kotlin analisados pelo parser do compilador: zero erro de sintaxe.
- 23 XML analisados sem erro.
- 206 chamadas aos novos componentes conferidas contra os parâmetros das suas assinaturas Kotlin.
- Compilação isolada Kotlin 2.0.21 + plugin Compose, Android 36, Material 3 1.3.2 e bibliotecas fixadas do projeto: tema, paleta, preferências, controles, navegação, ProductCard, StoreScreen, PointsScreen, ResetPasswordScreen, LiveScreen, CreatorWalletScreen e AuthScreen aprovados.
- Modelos reais e estado imutável real do app usados nessa compilação. ViewModel/serviços/plataforma foram substituídos por fixtures de assinatura nos limites do teste; isso não equivale à compilação integral do aplicativo.
- 36 testes JUnit existentes de busca/cache, atualização, entrada, requisições e startup aprovados na árvore modificada.
- Mudanças de código restritas à camada `ui`. Repositórios, ViewModel, modelos, contratos de banco, endpoints, versão, assinatura e configuração do Codemagic não foram modificados.

## Validação que depende do Codemagic/dispositivo

Tentativa local: `:app:compileDebugKotlin :app:compilePreviewKotlin`. O Gradle parou ao resolver `com.android.application` 8.10.1, antes da compilação do projeto. Não foi gerado APK e não foi executado teste visual em emulador/dispositivo neste ambiente.

No Codemagic, o workflow existente deve concluir compilação debug/preview, testes unitários, lint e geração dos APKs. Depois, conferir no aparelho:

1. Entrada, cadastro e nova senha, incluindo teclado aberto e campo de data.
2. Barra inferior, Home, busca, produto e loja com texto ampliado.
3. Feed e comentários, gravação/zoom e envio de vídeo/álbum.
4. Perfil, editar foto, visitas, curtidas e seguidores.
5. Chat: enviar, tentar novamente, anexar e abrir/fechar teclado.
6. Lives, carteira, VIP, configurações e painéis administrativos com dados reais.

Essa etapa permanece pendente; os testes isolados não garantem a compilação do APK nem substituem a revisão visual no aparelho.
