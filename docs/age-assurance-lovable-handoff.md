# AfiliShop — Handoff para Lovable Cloud

Status: **PREPARADO NO REPOSITÓRIO, NÃO APLICADO NO BANCO REAL**

Branch: `feat/android-1-4-24-social-polish`

## Migration para aplicar no banco compartilhado Lovable

`supabase/migrations/20261006001500_age_assurance_bands_immutable_birth_date.sql`

Essa migration:

- preserva a tabela existente `public.account_age_assurance`;
- não cria banco novo;
- não troca credenciais;
- adiciona `age_band` com as faixas normalizadas:
  - `under_13`
  - `teen_13_17`
  - `adult_18_plus`
  - `unknown`;
- mantém o estado de acesso existente (`age_unverified`, `verification_required`, `restricted_under_18`, `verified_18_plus`) para compatibilidade;
- migra registros existentes de forma fail-closed;
- torna `set_declared_birth_date()` imutável após a primeira data canônica;
- substitui o trigger de criação para NÃO ler `auth.users.raw_user_meta_data` como fonte oficial da data de nascimento;
- combina data declarada + Google Play usando sempre o resultado mais restritivo;
- não persiste os valores brutos de faixa recebidos do Google Play;
- mantém `social_features_allowed()` liberando escrita social somente para `verified_18_plus`.

## Dependência do Android

O Android da mesma branch já está preparado para ler:

- `declared_birth_date`
- `age_band`
- `status`

e usa um único fluxo `CheckingAge` depois de:

- login e-mail/senha;
- login Google;
- cadastro;
- recuperação de conta;
- sessão restaurada.

O APK final não deve ser gerado para validação integrada antes desta migration ser aplicada no banco compartilhado.

## Testes preparados, não executados contra o banco real

SQL:
`supabase/tests/age_assurance_bands_regression.sql`

Android:
- `android-native/source/app/src/test/java/com/afilishop/app/model/AgeAssuranceTest.kt`
- `android-native/source/app/src/test/java/com/afilishop/app/age/FakeAgeVerificationProviderTest.kt`

O workflow foi configurado para usar somente o PostgreSQL isolado de CI. Nenhum teste destrutivo deve ser executado contra um banco alternativo como substituto do banco Lovable.

## Retorno esperado da Lovable

Depois da aplicação no banco real, informar:

1. se a migration executou sem erro;
2. se `account_age_assurance.age_band` existe;
3. se `set_declared_birth_date()` recusa alteração de uma data já definida;
4. se novos usuários deixam `declared_birth_date` nulo mesmo que exista `birth_date` em `raw_user_meta_data`;
5. se `apply_play_age_assurance()` retorna corretamente:
   - menor de 13 -> `restricted_under_18` + `under_13`;
   - 13–17 -> `restricted_under_18` + `teen_13_17`;
   - 18+ compatível -> `verified_18_plus` + `adult_18_plus`;
6. se o schema cache/PostgREST foi recarregado.

Após essa confirmação, continuar os testes integrados Android + backend e só então preparar o APK/Codemagic.
