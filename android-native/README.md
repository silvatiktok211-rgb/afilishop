# AfiliShop Android — aplicativo canônico

Este diretório representa **somente o aplicativo nativo completo enviado pelo proprietário da AfiliShop**. Ele substitui o projeto Kotlin recomposto que estava gerando uma versão diferente ou vazia.

## Identidade obrigatória

- Arquivo: `base.apk`
- Tamanho exato: `284999512` bytes
- SHA-256: `d1107e95b4753ceae913a35e85d473b328bf59688d084401cb1761303b90310b`
- Pacote: `com.afilishop.app.debug`
- Versão: `1.0.0-debug`
- Download canônico: https://drive.google.com/uc?id=1YjGE07fXMaY3ZKVXk_qWJf58F1t9Fw8q&export=download

O APK não é armazenado diretamente no Git porque excede o limite de tamanho do GitHub. O workflow baixa a cópia canônica, exige o tamanho e o SHA-256 acima e só então publica o artefato para download.

## Código editável vinculado a esta referência

O projeto em `source/` é a única base editável permitida. Ele conserva a estrutura funcional identificada neste APK e todo novo build é publicado como prévia separada até ser testado no aparelho.

## Regra para alterações futuras

1. Nunca iniciar outro projeto Android vazio.
2. Nunca usar uma reconstrução que não seja conferida contra este SHA-256.
3. Toda recuperação de código ou patch deve partir deste APK e preservar suas telas, fluxos e integrações.
4. O projeto `android/` continua sendo somente o TWA do site e não substitui este aplicativo nativo.
5. O site/PWA, o Supabase, as migrations e os dados não pertencem a esta limpeza e devem permanecer intactos.
