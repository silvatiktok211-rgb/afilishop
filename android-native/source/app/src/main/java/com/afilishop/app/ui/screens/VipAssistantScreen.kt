package com.afilishop.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.afilishop.app.data.VipAiActionResponse
import com.afilishop.app.data.VipAiProduct
import com.afilishop.app.data.VipAiSearchResponse
import com.afilishop.app.data.VipAiUsage
import com.afilishop.app.data.VipAssistantConfig
import com.afilishop.app.data.VipAssistantRepository
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val VipOrange = Color(0xFFFF6A00)
private val VipGreen = Color(0xFF22D36B)
private val VipRed = Color(0xFFFF4D4F)
private val VipBlack = Color(0xFF050505)
private val VipSurface = Color(0xFF151515)
private val VipSurfaceSoft = Color(0xFF202124)
private val VipMuted = Color(0xFF9A9A9A)

private data class VipChatMessage(
    val id: Long,
    val assistant: Boolean,
    val text: String,
)

@Composable
fun VipAssistantScreen(
    padding: PaddingValues,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val repository = remember { VipAssistantRepository(context) }
    val scope = rememberCoroutineScope()
    val currency = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }
    val listState = rememberLazyListState()

    var assistantConfig by remember { mutableStateOf(VipAssistantConfig()) }
    var query by remember { mutableStateOf("") }
    var response by remember { mutableStateOf<VipAiSearchResponse?>(null) }
    var usage by remember { mutableStateOf<VipAiUsage?>(null) }
    var selectedProduct by remember { mutableStateOf<VipAiProduct?>(null) }
    var productDetail by remember { mutableStateOf<VipAiActionResponse?>(null) }
    var pendingId by remember { mutableStateOf<String?>(null) }
    var affiliateUrl by remember { mutableStateOf("") }
    var affiliateValidated by remember { mutableStateOf(false) }
    var publishedSlot by remember { mutableStateOf<Int?>(null) }
    var loading by remember { mutableStateOf(false) }
    var messages by remember {
        mutableStateOf(
            listOf(
                VipChatMessage(
                    id = System.nanoTime(),
                    assistant = true,
                    text = greetingForDevice(),
                ),
            ),
        )
    }

    fun pushAssistant(text: String) {
        if (text.isBlank()) return
        messages = messages + VipChatMessage(System.nanoTime(), true, text)
    }

    fun pushUser(text: String) {
        if (text.isBlank()) return
        messages = messages + VipChatMessage(System.nanoTime(), false, text)
    }

    fun resetFlow() {
        response = null
        selectedProduct = null
        productDetail = null
        pendingId = null
        affiliateUrl = ""
        affiliateValidated = false
        publishedSlot = null
        query = ""
        messages = listOf(
            VipChatMessage(
                id = System.nanoTime(),
                assistant = true,
                text = greetingForDevice(),
            ),
        )
    }

    fun runSearch(text: String = query, expand: Boolean = false) {
        val term = text.trim()
        if (term.length < 2 || loading || !assistantConfig.enabled) return
        if (!expand) {
            pushUser(term)
            query = ""
        }
        loading = true
        scope.launch {
            repository.search(term, expand)
                .onSuccess {
                    response = it
                    usage = it.usage ?: usage
                    if (!expand) {
                        selectedProduct = null
                        productDetail = null
                        pendingId = null
                        affiliateUrl = ""
                        affiliateValidated = false
                        publishedSlot = null
                    }
                    pushAssistant(
                        it.message?.takeIf(String::isNotBlank)
                            ?: if (it.results.isEmpty()) "Não encontrei uma opção exata. Tente detalhar mais o produto."
                            else "Encontrei ${it.results.size} opções. Escolha a que você quer publicar.",
                    )
                }
                .onFailure {
                    pushAssistant(it.message ?: "Não consegui pesquisar agora. Tente novamente.")
                }
            loading = false
        }
    }

    fun selectProduct(product: VipAiProduct) {
        if (loading || !assistantConfig.enabled) return
        pushUser("Quero este: ${product.title.take(70)}")
        loading = true
        scope.launch {
            repository.select(product)
                .onSuccess { selection ->
                    val nextPendingId = selection.pendingId
                    if (nextPendingId.isNullOrBlank()) {
                        pushAssistant("Não consegui preparar esse produto. Escolha outra opção.")
                    } else {
                        pendingId = nextPendingId
                        selectedProduct = product
                        repository.detail(product.id, nextPendingId)
                            .onSuccess { detail ->
                                productDetail = detail
                                usage = detail.usage ?: usage
                                pushAssistant("Ótima escolha! Agora cole o link de afiliado deste produto para eu validar.")
                            }
                            .onFailure {
                                pushAssistant(it.message ?: "Não consegui confirmar os detalhes desse produto.")
                            }
                    }
                }
                .onFailure {
                    pushAssistant(it.message ?: "Não consegui selecionar esse produto.")
                }
            loading = false
        }
    }

    fun validateAffiliate() {
        val id = pendingId ?: return
        val link = affiliateUrl.trim()
        if (link.length < 8 || loading || !assistantConfig.enabled) return
        pushUser("Validar meu link de afiliado")
        loading = true
        scope.launch {
            repository.validate(id, link)
                .onSuccess {
                    affiliateValidated = it.verified == true || it.affiliateVerified == true || it.ok
                    usage = it.usage ?: usage
                    if (affiliateValidated) {
                        pushAssistant("Link validado. Está tudo pronto para publicar o produto na sua vitrine.")
                    } else {
                        pushAssistant(it.message ?: "O link foi recebido, mas precisa ser conferido antes de publicar.")
                    }
                }
                .onFailure {
                    affiliateValidated = false
                    pushAssistant(it.message ?: "Esse link não pôde ser validado. Confira se pertence ao produto escolhido.")
                }
            loading = false
        }
    }

    fun publishProduct() {
        val id = pendingId ?: return
        if (!affiliateValidated || loading || !assistantConfig.enabled) return
        loading = true
        scope.launch {
            repository.publish(id, affiliateUrl)
                .onSuccess {
                    publishedSlot = it.slot
                    usage = it.usage ?: usage
                    pushAssistant(
                        "Produto publicado com sucesso${it.slot?.let { slot -> " no slot $slot" }.orEmpty()}! Já está na sua vitrine.",
                    )
                }
                .onFailure {
                    pushAssistant(it.message ?: "Não consegui publicar esse produto agora.")
                }
            loading = false
        }
    }

    fun deleteLastPublication() {
        val slot = publishedSlot ?: return
        if (loading || !assistantConfig.enabled) return
        loading = true
        scope.launch {
            repository.delete(slot)
                .onSuccess {
                    publishedSlot = null
                    affiliateValidated = false
                    usage = it.usage ?: usage
                    pushAssistant("Publicação removida da sua vitrine.")
                }
                .onFailure {
                    pushAssistant(it.message ?: "Não consegui remover a publicação.")
                }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        repository.usage().onSuccess { usage = it.usage }
    }

    LaunchedEffect(Unit) {
        while (true) {
            repository.config().onSuccess { result ->
                result.config?.let { fresh ->
                    val wasEnabled = assistantConfig.enabled
                    assistantConfig = fresh
                    if (wasEnabled && !fresh.enabled) {
                        pushAssistant(fresh.statusMessage.ifBlank { "Assistente temporariamente em manutenção." })
                    }
                }
            }
            delay(30_000)
        }
    }

    LaunchedEffect(messages.size, response?.results?.size, selectedProduct?.id, affiliateValidated, publishedSlot) {
        delay(80)
        if (listState.layoutInfo.totalItemsCount > 0) {
            listState.animateScrollToItem(listState.layoutInfo.totalItemsCount - 1)
        }
    }

    DisposableEffect(repository) {
        onDispose { repository.close() }
    }

    val step = when {
        publishedSlot != null -> 4
        affiliateValidated -> 3
        selectedProduct != null -> 2
        response?.results?.isNotEmpty() == true -> 1
        else -> 0
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        containerColor = VipBlack,
        topBar = {
            VipAssistantHeader(
                config = assistantConfig,
                usage = usage,
                onBack = onBack,
            )
        },
        bottomBar = {
            VipComposer(
                enabled = assistantConfig.enabled && !loading,
                loading = loading,
                query = query,
                onQueryChange = { query = it.take(250) },
                selectedProduct = selectedProduct,
                affiliateUrl = affiliateUrl,
                onAffiliateUrlChange = {
                    affiliateUrl = it.take(700)
                    affiliateValidated = false
                },
                affiliateValidated = affiliateValidated,
                publishedSlot = publishedSlot,
                onSearch = { runSearch() },
                onValidate = ::validateAffiliate,
                onPublish = ::publishProduct,
                onReset = ::resetFlow,
                onDelete = ::deleteLastPublication,
                onPasteAffiliate = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val pasted = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                    if (pasted.isNotBlank()) {
                        affiliateUrl = pasted.take(700)
                        affiliateValidated = false
                    }
                },
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(VipBlack)
                .padding(inner),
        ) {
            VipProgress(step = step)

            if (!assistantConfig.enabled) {
                MaintenanceBanner(assistantConfig.statusMessage)
            }

            if (loading) {
                androidx.compose.material3.LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = VipOrange,
                    trackColor = Color(0xFF2A2A2A),
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (messages.size == 1 && response == null && selectedProduct == null) {
                    item {
                        WelcomeCard(
                            assistantName = assistantConfig.name,
                            onSuggestion = { suggestion ->
                                query = suggestion
                                runSearch(suggestion)
                            },
                            enabled = assistantConfig.enabled && !loading,
                        )
                    }
                }

                items(messages, key = { it.id }) { message ->
                    ChatBubble(
                        message = message,
                        config = assistantConfig,
                    )
                }

                val products = response?.results.orEmpty()
                if (products.isNotEmpty() && selectedProduct == null) {
                    item {
                        ProductResultsRow(
                            products = products,
                            currency = currency,
                            enabled = assistantConfig.enabled && !loading,
                            onSelect = ::selectProduct,
                        )
                    }
                    if (products.size < 3 && response?.ok == true) {
                        item {
                            OutlinedButton(
                                onClick = { runSearch(text = query.ifBlank { "produto" }, expand = true) },
                                enabled = assistantConfig.enabled && !loading,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Text("Ver mais opções", color = Color.White)
                            }
                        }
                    }
                }

                selectedProduct?.let { product ->
                    item {
                        SelectedProductCard(
                            product = product,
                            detail = productDetail,
                            currency = currency,
                            validated = affiliateValidated,
                            publishedSlot = publishedSlot,
                        )
                    }
                }

                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}

@Composable
private fun VipAssistantHeader(
    config: VipAssistantConfig,
    usage: VipAiUsage?,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(VipBlack)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White)
        }
        AssistantAvatar(config = config, size = 50)
        Column(
            modifier = Modifier.padding(start = 10.dp).weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    config.name.ifBlank { "Assistente VIP" },
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "VIP",
                    color = VipOrange,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .background(Color(0xFF321703), RoundedCornerShape(999.dp))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(if (config.enabled) VipGreen else VipRed, CircleShape),
                )
                Text(
                    config.statusMessage.ifBlank { if (config.enabled) "Online agora" else "Em manutenção" },
                    color = if (config.enabled) Color(0xFFD6D6D6) else VipRed,
                    modifier = Modifier.padding(start = 6.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
            }
        }
        usage?.let {
            if (it.limit > 0) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "${it.remaining}",
                        color = VipOrange,
                        fontWeight = FontWeight.Black,
                    )
                    Text(
                        "buscas",
                        color = VipMuted,
                        style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun VipProgress(step: Int) {
    val labels = listOf("Buscar", "Escolher", "Validar link", "Publicar")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0B0B0B))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val active = index <= step
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(27.dp)
                        .background(if (active) VipOrange else Color(0xFF303136), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        (index + 1).toString(),
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                    )
                }
                Text(
                    label,
                    color = if (active) VipOrange else VipMuted,
                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(top = 4.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun MaintenanceBanner(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF351416)),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text("Assistente em manutenção", color = VipRed, fontWeight = FontWeight.Black)
            Text(
                message.ifBlank { "Voltamos em breve." },
                color = Color(0xFFE5B9BA),
                modifier = Modifier.padding(top = 3.dp),
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun WelcomeCard(
    assistantName: String,
    onSuggestion: (String) -> Unit,
    enabled: Boolean,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111111)),
    ) {
        Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Encontre. Publique. Venda mais.",
                color = Color.White,
                fontWeight = FontWeight.Black,
                style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
            )
            Text(
                "${assistantName.ifBlank { "Assistente VIP" }} encontra produtos do Mercado Livre, confere os dados e ajuda você a publicar na vitrine.",
                color = VipMuted,
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickAction(
                    label = "iPhone 15 até R$ 4.000",
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    onClick = { onSuggestion("iPhone 15 até R$ 4.000") },
                )
                QuickAction(
                    label = "Fone Bluetooth",
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    onClick = { onSuggestion("Fone Bluetooth") },
                )
            }
        }
    }
}

@Composable
private fun QuickAction(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Icon(Icons.Default.Search, null, tint = VipOrange, modifier = Modifier.size(16.dp))
        Text(
            label,
            color = Color.White,
            modifier = Modifier.padding(start = 6.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun ChatBubble(
    message: VipChatMessage,
    config: VipAssistantConfig,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.assistant) Arrangement.Start else Arrangement.End,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (message.assistant) {
            AssistantAvatar(config = config, size = 31)
            Spacer(Modifier.width(7.dp))
        }
        Card(
            modifier = Modifier.fillMaxWidth(0.84f),
            shape = if (message.assistant) {
                RoundedCornerShape(18.dp, 18.dp, 18.dp, 5.dp)
            } else {
                RoundedCornerShape(18.dp, 18.dp, 5.dp, 18.dp)
            },
            colors = CardDefaults.cardColors(
                containerColor = if (message.assistant) VipSurfaceSoft else VipOrange,
            ),
        ) {
            Text(
                message.text,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun AssistantAvatar(config: VipAssistantConfig, size: Int) {
    if (config.avatarUrl.isNotBlank()) {
        AsyncImage(
            model = config.avatarUrl,
            contentDescription = config.name,
            modifier = Modifier.size(size.dp).clip(CircleShape).background(Color(0xFF201006)),
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(
            modifier = Modifier.size(size.dp).background(Color(0xFF2B1404), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.AutoAwesome,
                null,
                tint = VipOrange,
                modifier = Modifier.size((size * 0.46f).dp),
            )
        }
    }
}

@Composable
private fun ProductResultsRow(
    products: List<VipAiProduct>,
    currency: NumberFormat,
    enabled: Boolean,
    onSelect: (VipAiProduct) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(products, key = { it.id }) { product ->
            Card(
                modifier = Modifier.width(220.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = VipSurface),
            ) {
                Column(Modifier.padding(10.dp)) {
                    AsyncImage(
                        model = product.thumbnail,
                        contentDescription = product.title,
                        modifier = Modifier.fillMaxWidth().height(145.dp).clip(RoundedCornerShape(14.dp)).background(Color.White),
                        contentScale = ContentScale.Fit,
                    )
                    Text(
                        product.title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 9.dp),
                    )
                    if (product.rating != null) {
                        Text(
                            "★ ${String.format(Locale.US, "%.1f", product.rating)}${product.ratingCount?.let { " (${compactCount(it)})" }.orEmpty()}",
                            color = Color(0xFFFFC107),
                            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 5.dp)) {
                        Text(
                            currency.format(product.price),
                            color = VipOrange,
                            fontWeight = FontWeight.Black,
                            style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                        )
                        product.originalPrice?.takeIf { it > product.price }?.let {
                            Text(
                                currency.format(it),
                                color = VipMuted,
                                textDecoration = TextDecoration.LineThrough,
                                style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                    if (product.freeShipping) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 5.dp)) {
                            Icon(Icons.Default.LocalShipping, null, tint = VipGreen, modifier = Modifier.size(16.dp))
                            Text("Frete grátis", color = VipGreen, modifier = Modifier.padding(start = 5.dp))
                        }
                    }
                    Button(
                        onClick = { onSelect(product) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = VipOrange),
                        shape = RoundedCornerShape(13.dp),
                    ) {
                        Text("Escolher", fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedProductCard(
    product: VipAiProduct,
    detail: VipAiActionResponse?,
    currency: NumberFormat,
    validated: Boolean,
    publishedSlot: Int?,
) {
    val image = detail?.images?.firstOrNull() ?: detail?.thumbnail ?: product.thumbnail
    val price = detail?.price?.takeIf { it > 0 } ?: product.price
    val oldPrice = detail?.originalPrice ?: product.originalPrice
    val freeShipping = detail?.freeShipping ?: product.freeShipping

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = VipSurface),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = image,
                    contentDescription = product.title,
                    modifier = Modifier.size(78.dp).clip(RoundedCornerShape(14.dp)).background(Color.White),
                    contentScale = ContentScale.Fit,
                )
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(
                        detail?.title ?: product.title,
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 5.dp)) {
                        Text(currency.format(price), color = VipOrange, fontWeight = FontWeight.Black)
                        oldPrice?.takeIf { it > price }?.let {
                            Text(
                                currency.format(it),
                                color = VipMuted,
                                textDecoration = TextDecoration.LineThrough,
                                style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(start = 7.dp),
                            )
                        }
                    }
                    if (freeShipping) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                            Icon(Icons.Default.LocalShipping, null, tint = VipGreen, modifier = Modifier.size(15.dp))
                            Text("Frete grátis", color = VipGreen, modifier = Modifier.padding(start = 5.dp), style = androidx.compose.material3.MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            when {
                publishedSlot != null -> StatusPill("Publicado no slot $publishedSlot", VipGreen)
                validated -> StatusPill("Link validado • pronto para publicar", VipGreen)
                else -> StatusPill("Aguardando link de afiliado", VipOrange)
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(color.copy(alpha = 0.13f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.CheckCircle, null, tint = color, modifier = Modifier.size(18.dp))
        Text(text, color = color, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 7.dp))
    }
}

@Composable
private fun VipComposer(
    enabled: Boolean,
    loading: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    selectedProduct: VipAiProduct?,
    affiliateUrl: String,
    onAffiliateUrlChange: (String) -> Unit,
    affiliateValidated: Boolean,
    publishedSlot: Int?,
    onSearch: () -> Unit,
    onValidate: () -> Unit,
    onPublish: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit,
    onPasteAffiliate: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF090909))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when {
            publishedSlot != null -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onDelete,
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Default.Delete, null, tint = VipRed)
                        Text("Remover", color = VipRed, modifier = Modifier.padding(start = 6.dp))
                    }
                    Button(
                        onClick = onReset,
                        enabled = !loading,
                        modifier = Modifier.weight(1.4f),
                        colors = ButtonDefaults.buttonColors(containerColor = VipOrange),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("Nova publicação", fontWeight = FontWeight.Black)
                    }
                }
            }

            selectedProduct != null && affiliateValidated -> {
                Button(
                    onClick = onPublish,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VipOrange),
                    shape = RoundedCornerShape(17.dp),
                ) {
                    if (loading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(Icons.Default.Send, null)
                        Text("Publicar produto", fontWeight = FontWeight.Black, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }

            selectedProduct != null -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    OutlinedTextField(
                        value = affiliateUrl,
                        onValueChange = onAffiliateUrlChange,
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Cole seu link de afiliado") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                    )
                    TextButton(onClick = onPasteAffiliate, enabled = enabled) {
                        Text("Colar", color = VipOrange, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onValidate, enabled = enabled && affiliateUrl.trim().length >= 8) {
                        Icon(Icons.Default.Send, "Validar link", tint = VipOrange)
                    }
                }
            }

            else -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(if (enabled) "O que você quer publicar?" else "Assistente em manutenção") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        singleLine = true,
                        enabled = enabled,
                        shape = RoundedCornerShape(18.dp),
                    )
                    IconButton(onClick = onSearch, enabled = enabled && query.trim().length >= 2) {
                        if (loading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = VipOrange)
                        } else {
                            Icon(Icons.Default.Send, "Enviar", tint = VipOrange)
                        }
                    }
                }
            }
        }
    }
}

private fun greetingForDevice(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "Bom dia! O que vamos publicar hoje?"
        in 12..17 -> "Boa tarde! O que vamos publicar hoje?"
        else -> "Boa noite! O que vamos publicar hoje?"
    }
}

private fun compactCount(value: Int): String = when {
    value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0).replace(".0", "")
    value >= 1_000 -> String.format(Locale.US, "%.1fk", value / 1_000.0).replace(".0", "")
    else -> value.toString()
}
