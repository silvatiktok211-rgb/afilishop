package com.afilishop.app.util

import java.net.URI
import java.text.Normalizer
import java.util.Locale

/** UI copy describes available evidence, never promises that a link resolved or a price was verified. */
object VipAssistantConversation {
    private val links = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val stores = setOf("mercadolivre.com.br", "mercadolivre.com", "mercadolibre.com.br", "mercadolibre.com", "meli.la")

    fun sharedLink(message: String): String? = links.findAll(message).map { it.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}') }
        .firstOrNull { link ->
            val uri = runCatching { URI(link) }.getOrNull()
            val host = uri?.host?.lowercase(Locale.ROOT).orEmpty()
            uri?.userInfo == null && stores.any { host == it || host.endsWith(".$it") }
        }

    fun greeting(firstName: String?, hour: Int): String {
        val greeting = when (hour) { in 5..11 -> "Bom dia"; in 12..17 -> "Boa tarde"; else -> "Boa noite" }
        return "$greeting${name(firstName)}! O que você quer encontrar hoje? Pode mandar o nome do produto ou o link compartilhado do Mercado Livre."
    }

    fun reply(value: String, firstName: String?, hour: Int, hasUnresolvedLink: Boolean): String? {
        val text = Normalizer.normalize(value, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
            .lowercase(Locale.ROOT).replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
        return when (text) {
            "oi", "ola", "opa", "bom dia", "boa tarde", "boa noite", "e ai" -> greeting(firstName, hour)
            "tudo bem", "como vai", "como voce esta" -> "Tudo bem${name(firstName)}! E com você? Me conta o que está procurando."
            "me ajuda", "ajuda", "preciso de ajuda", "e agora" -> if (hasUnresolvedLink) missingLinkDetails()
                else "Claro${name(firstName)}. Qual produto você quer encontrar? Pode mandar o nome ou o link do Mercado Livre."
            "nao funcionou", "nao deu certo", "nao abriu", "nao carregou", "nao conseguiu", "nao consegue abrir o link" ->
                if (hasUnresolvedLink) "Vamos tentar pelo nome, então. Qual é o produto? Se souber a marca ou o modelo, me diga também."
                else "Me conta o que aconteceu e qual produto você estava tentando encontrar."
            "obrigado", "obrigada", "valeu", "vlw" -> "Por nada${name(firstName)}! Se precisar, estou por aqui."
            else -> null
        }
    }

    fun searchResult(count: Int, usedLink: Boolean): String = when {
        count == 0 && usedLink -> missingLinkDetails()
        count == 0 -> "Não encontrei uma opção para essa busca. Qual é a marca ou o modelo? Com esse detalhe, posso tentar de novo."
        count == 1 && usedLink -> "Encontrei esta opção para o link que você mandou. Confira se é o produto certo e toque em ‘Usar este produto’."
        usedLink -> "Separei $count opções para você conferir. Veja qual corresponde ao seu link e toque em ‘Usar este produto’."
        count == 1 -> "Encontrei uma opção. Veja se é o que você procura; se for, toque em ‘Usar este produto’."
        else -> "Encontrei $count opções. Confira os detalhes e escolha a que você procura."
    }

    fun searchFailure(usedLink: Boolean): String = if (usedLink)
        "Recebi seu link, mas não consegui concluir a consulta agora. Você pode tentar de novo daqui a pouco ou me mandar o nome do produto."
        else "Não consegui concluir a busca agora. Tente novamente daqui a pouco."

    fun failure(code: String?, status: Int?, fallback: String): String = when {
        code == "daily_limit_reached" -> "Você usou as buscas por nome disponíveis hoje. Ainda pode me enviar o link compartilhado de um produto do Mercado Livre."
        code == "unauthorized" || status == 401 -> "Sua sessão precisa ser renovada. Entre na conta novamente para continuar."
        status == 403 -> "Esta ação não está disponível para sua conta agora. Confira os requisitos de acesso à IA no aplicativo."
        status == 429 -> "Vamos esperar um pouco antes de tentar de novo? Recebi muitas solicitações em pouco tempo."
        code == "product_mismatch" -> "Esse link parece ser de outro produto. Confira o anúncio escolhido e envie o link de afiliado correspondente."
        code == "invalid_link" -> "Não consegui validar esse link. Confira se você copiou o link de afiliado completo do produto escolhido."
        code == "pending_not_found" -> "Preciso que você escolha o produto novamente para continuar."
        code == "product_unavailable" -> "Não consegui confirmar os dados desse anúncio agora. Tente novamente daqui a pouco ou escolha outra opção."
        code == "slot_limit_reached" -> "Sua vitrine está sem espaço para outro produto. Remova uma publicação antes de tentar novamente."
        code == "category_missing" -> "Não consegui identificar a categoria desse produto. Tente selecionar o anúncio novamente."
        else -> fallback
    }

    private fun missingLinkDetails() = "Recebi seu link do Mercado Livre, mas não consegui carregar os detalhes do produto por aqui. Pode me dizer o nome e, se souber, a marca ou o modelo? Assim eu tento buscar de outro jeito."
    private fun name(value: String?) = value?.trim()?.takeIf(String::isNotBlank)?.let { ", $it" }.orEmpty()
}
