package com.afilishop.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Tune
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.R
import com.afilishop.app.data.VipAiActionResponse
import com.afilishop.app.data.VipAiProduct
import com.afilishop.app.data.VipAiSearchResponse
import com.afilishop.app.data.VipAiUsage
import com.afilishop.app.data.VipAssistantConfig
import com.afilishop.app.data.VipAssistantRepository
import java.text.Normalizer
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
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
    val time: String = chatTime(),
)

@Composable
fun VipAssistantScreen(
    padding: PaddingValues,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val repository = remember { VipAssistantRepository(context) }
    val lifecycleOwner = LocalLifecycleOwner.current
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
    var firstName by remember { mutableStateOf<String?>(null) }
    var lastMercadoLivreLink by remember { mutableStateOf("") }
    var lastSearchTerm by remember { mutableStateOf("") }
    var favoriteProductIds by remember { mutableStateOf(setOf<String>()) }
    var messages by remember {
        mutableStateOf(
            listOf(
                VipChatMessage(
                    id = System.nanoTime(),
                    assistant = true,
                    text = greetingForDevice(null),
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
        lastMercadoLivreLink = ""
        messages = listOf(
            VipChatMessage(
                id = System.nanoTime(),
                assistant = true,
                text = greetingForDevice(firstName),
            ),
        )
    }

    fun runSearch(text: String = query, expand: Boolean = false) {
        val term = text.trim()
        if (term.length < 2 || loading || !assistantConfig.enabled) return

        if (!expand) {
            pushUser(term)
            lastSearchTerm = term
            query = ""

            conversationalReply(term, firstName)?.let { reply ->
                pushAssistant(reply)
                return
            }
        }

        val directLink = looksLikeMercadoLivreLink(term)
        if (!expand) {
            lastMercadoLivreLink = if (directLink) term else ""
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
                        smartSearchMessage(
                            response = it,
                            usedDirectLink = directLink || it.directLink,
                        ),
                    )
                }
                .onFailure {
                    pushAssistant(
                        it.message
                            ?: "Não consegui pesquisar agora. Se você tiver o link de afiliado do Mercado Livre, pode colar aqui e tentar novamente.",
                    )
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
                                if (lastMercadoLivreLink.isNotBlank()) {
                                    affiliateUrl = lastMercadoLivreLink.take(2_048)
                                    pushAssistant(
                                        "Encontrei os detalhes desse anúncio. Como você já me enviou o link do Mercado Livre, deixei ele preenchido abaixo. Toque em validar para eu conferir se corresponde ao produto escolhido.",
                                    )
                                } else {
                                    pushAssistant(
                                        "Ótima escolha! Para eu confirmar o anúncio correto e manter seu rastreamento, cole agora o link de afiliado deste mesmo produto no Mercado Livre.",
                                    )
                                }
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
                        pushAssistant(
                            if (it.verified == true || it.affiliateVerified == true) {
                                "Perfeito! O link corresponde ao produto selecionado. Está tudo pronto para publicar na sua vitrine."
                            } else {
                                it.message
                                    ?: "Recebi o link. Ele foi aceito, mas confira se é realmente o seu link de afiliado antes de publicar."
                            },
                        )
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
        firstName = repository.currentUserFirstName()
        if (messages.size == 1 && response == null && selectedProduct == null) {
            messages = listOf(
                VipChatMessage(
                    id = System.nanoTime(),
                    assistant = true,
                    text = greetingForDevice(firstName),
                ),
            )
        }
        repository.usage().onSuccess { usage = it.usage }
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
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
                onQueryChange = { query = it.take(2_048) },
                selectedProduct = selectedProduct,
                affiliateUrl = affiliateUrl,
                onAffiliateUrlChange = {
                    affiliateUrl = it.take(2_048)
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
                        affiliateUrl = pasted.take(2_048)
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
                            favoriteProductIds = favoriteProductIds,
                            onFavorite = { productId ->
                                favoriteProductIds = if (productId in favoriteProductIds) {
                                    favoriteProductIds - productId
                                } else {
                                    favoriteProductIds + productId
                                }
                            },
                            onSelect = ::selectProduct,
                        )
                    }
                    item {
                        AssistantPromptCard(
                            config = assistantConfig,
                            text = "Quer que eu te mostre mais opções, compare alguns modelos ou já te ajude a criar um post?",
                        )
                    }
                    item {
                        QuickChatActions(
                            enabled = assistantConfig.enabled && !loading,
                            onMore = {
                                runSearch(
                                    text = lastSearchTerm.ifBlank { "produto" },
                                    expand = true,
                                )
                            },
                            onCompare = {
                                val first = products.getOrNull(0)
                                val second = products.getOrNull(1)
                                if (first != null && second != null) {
                                    pushAssistant(
                                        "Comparando: ${first.title.take(42)} custa ${currency.format(first.price)}; " +
                                            "${second.title.take(42)} custa ${currency.format(second.price)}. " +
                                            "Confira também avaliação e frete antes de escolher.",
                                    )
                                } else {
                                    pushAssistant("Preciso de pelo menos duas opções para comparar.")
                                }
                            },
                            onCreatePost = {
                                pushAssistant("Toque em ‘Usar este produto’ no item escolhido. Depois eu valido seu link e preparo a publicação.")
                            },
                            onFilters = {
                                query = "Quero filtrar por preço, avaliação e frete"
                            },
                        )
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
            .background(Color(0xFF070809))
            .padding(start = 6.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White, modifier = Modifier.size(30.dp))
        }
        AssistantAvatar(config = config, size = 58)
        Column(
            modifier = Modifier.padding(start = 12.dp).weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    config.name.ifBlank { "IA AfiliShop" },
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "VIP",
                    color = VipOrange,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier
                        .padding(start = 9.dp)
                        .background(Color(0xFF1B0D03), RoundedCornerShape(999.dp))
                        .border(BorderStroke(1.dp, VipOrange.copy(alpha = 0.85f)), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
                )
            }
            Text(
                "Seu assistente de compras e vendas",
                color = Color(0xFFB8B8B8),
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(9.dp).background(if (config.enabled) VipGreen else VipRed, CircleShape))
                Text(
                    if (config.enabled) "Online" else "Indisponível",
                    color = Color(0xFFE6E6E6),
                    modifier = Modifier.padding(start = 6.dp),
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
            }
        }
        IconButton(onClick = { }) {
            Icon(Icons.Default.MoreVert, "Mais opções", tint = Color.White, modifier = Modifier.size(28.dp))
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
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(
            "Sugestões rápidas",
            color = VipMuted,
            fontWeight = FontWeight.Bold,
            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { QuickAction("Produtos em alta", enabled) { onSuggestion("produtos em alta") } }
            item { QuickAction("Até R$ 100", enabled) { onSuggestion("produtos em alta até R$ 100") } }
            item { QuickAction("Eletrônicos", enabled) { onSuggestion("eletrônicos em alta") } }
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
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, VipOrange.copy(alpha = 0.85f)),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFF0A0A0B), contentColor = Color.White),
    ) {
        Icon(Icons.Default.Search, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Text(label, modifier = Modifier.padding(start = 7.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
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
            AssistantAvatar(config = config, size = 38)
            Spacer(Modifier.width(8.dp))
        }
        Card(
            modifier = Modifier.fillMaxWidth(if (message.assistant) 0.72f else 0.58f),
            shape = if (message.assistant) RoundedCornerShape(19.dp, 19.dp, 19.dp, 5.dp) else RoundedCornerShape(19.dp, 19.dp, 5.dp, 19.dp),
            colors = CardDefaults.cardColors(containerColor = if (message.assistant) Color(0xFF171A1F) else Color(0xFFFF7628)),
        ) {
            Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp)) {
                Text(
                    message.text,
                    color = if (message.assistant) Color.White else Color.Black,
                    style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                )
                Text(
                    if (message.assistant) message.time else "${message.time}  ✓✓",
                    modifier = Modifier.align(Alignment.End).padding(top = 3.dp),
                    color = if (message.assistant) Color(0xFF7E8188) else Color(0xFF6E2D0A),
                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun AssistantAvatar(config: VipAssistantConfig, size: Int) {
    AsyncImage(
        model = config.avatarUrl.takeIf { it.isNotBlank() } ?: R.drawable.ai_vip_avatar,
        contentDescription = config.name.ifBlank { "IA AfiliShop" },
        modifier = Modifier.size(size.dp).clip(CircleShape).background(Color(0xFF080808)),
        contentScale = ContentScale.Crop,
    )
}

@Composable
private fun ProductResultsRow(
    products: List<VipAiProduct>,
    currency: NumberFormat,
    enabled: Boolean,
    favoriteProductIds: Set<String>,
    onFavorite: (String) -> Unit,
    onSelect: (VipAiProduct) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 10.dp)) {
        items(products, key = { it.id }) { product ->
            val tag = when {
                product.originalPrice != null && product.originalPrice > product.price -> "Oferta"
                product.price in 0.01..100.0 -> "Bom e barato"
                product.soldQuantity >= 1000 -> "Mais vendido"
                else -> "Recomendado"
            }
            Card(
                modifier = Modifier.width(238.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF101214)),
                border = BorderStroke(1.dp, Color(0xFF33363A)),
            ) {
                Column(Modifier.padding(10.dp)) {
                    Box(modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1C1D20))) {
                        AsyncImage(model = product.thumbnail, contentDescription = product.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        Text(
                            tag,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .background(
                                    when (tag) {
                                        "Oferta" -> Color(0xFFFF315E)
                                        "Bom e barato" -> Color(0xFF2D73FF)
                                        else -> VipOrange
                                    },
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                        )
                        IconButton(onClick = { onFavorite(product.id) }, modifier = Modifier.align(Alignment.TopEnd)) {
                            Icon(if (product.id in favoriteProductIds) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favoritar", tint = Color.White)
                        }
                    }
                    Text(product.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                    product.rating?.let { rating ->
                        Text(
                            "★ ${String.format(Locale.US, "%.1f", rating)}${product.ratingCount?.let { " (${compactCount(it)})" }.orEmpty()}",
                            color = Color(0xFFFFC107),
                            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(top = 5.dp),
                        )
                    }
                    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 5.dp)) {
                        Text(currency.format(product.price), color = Color.White, fontWeight = FontWeight.Black, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                        product.originalPrice?.takeIf { it > product.price }?.let {
                            Text(currency.format(it), color = VipMuted, textDecoration = TextDecoration.LineThrough, style = androidx.compose.material3.MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                    Text(
                        "Comissão de afiliado",
                        color = VipGreen,
                        modifier = Modifier.padding(top = 7.dp).background(Color(0xFF082916), RoundedCornerShape(999.dp)).border(BorderStroke(1.dp, VipGreen.copy(alpha = 0.7f)), RoundedCornerShape(999.dp)).padding(horizontal = 9.dp, vertical = 4.dp),
                        style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Button(
                        onClick = { onSelect(product) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(45.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF7628), contentColor = Color.Black),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Usar este produto", fontWeight = FontWeight.Black) }
                }
            }
        }
    }
}

@Composable
private fun AssistantPromptCard(config: VipAssistantConfig, text: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        AssistantAvatar(config = config, size = 38)
        Spacer(Modifier.width(8.dp))
        Card(
            modifier = Modifier.fillMaxWidth(0.78f),
            shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 5.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF171A1F)),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(text, color = Color.White, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge)
                Text(chatTime(), modifier = Modifier.align(Alignment.End).padding(top = 3.dp), color = Color(0xFF7E8188), style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun QuickChatActions(
    enabled: Boolean,
    onMore: () -> Unit,
    onCompare: () -> Unit,
    onCreatePost: () -> Unit,
    onFilters: () -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 1.dp)) {
        item { ChatActionChip("Mais opções", Icons.Default.Search, enabled, onMore) }
        item { ChatActionChip("Comparar", Icons.Default.CompareArrows, enabled, onCompare) }
        item { ChatActionChip("Criar post", Icons.Default.Description, enabled, onCreatePost) }
        item { ChatActionChip("Filtros", Icons.Default.Tune, enabled, onFilters) }
    }
}

@Composable
private fun ChatActionChip(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, VipOrange),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFF070809), contentColor = Color.White),
        contentPadding = PaddingValues(horizontal = 15.dp, vertical = 9.dp),
    ) {
        Icon(icon, null, modifier = Modifier.size(18.dp))
        Text(text, modifier = Modifier.padding(start = 7.dp), fontWeight = FontWeight.SemiBold)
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
            .background(Color(0xFF070809))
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = { },
                        enabled = enabled,
                        modifier = Modifier.size(48.dp).background(Color(0xFF24272D), CircleShape),
                    ) { Icon(Icons.Default.Add, "Adicionar", tint = Color.White) }
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(if (enabled) "Digite sua mensagem..." else "Assistente em manutenção", color = Color(0xFF777A82)) },
                        singleLine = true,
                        enabled = enabled,
                        shape = RoundedCornerShape(999.dp),
                    )
                    IconButton(
                        onClick = { },
                        enabled = enabled,
                        modifier = Modifier.size(48.dp).background(Color(0xFF24272D), CircleShape),
                    ) { Icon(Icons.Default.Mic, "Microfone", tint = Color.White) }
                    IconButton(
                        onClick = onSearch,
                        enabled = enabled && query.trim().length >= 2,
                        modifier = Modifier.size(48.dp).background(Color(0xFFFF7628), CircleShape),
                    ) {
                        if (loading) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                        else Icon(Icons.Default.Send, "Enviar", tint = Color.White, modifier = Modifier.size(23.dp))
                    }
                }
            }
        }
    }
}

private fun greetingForDevice(firstName: String?): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val greeting = when (hour) {
        in 5..11 -> "Bom dia"
        in 12..17 -> "Boa tarde"
        else -> "Boa noite"
    }
    val name = firstName?.trim()?.takeIf { it.isNotBlank() }?.let { ", $it" }.orEmpty()
    return "$greeting$name 👋 Como posso te ajudar hoje? Se você já tiver o link de afiliado do Mercado Livre, cole aqui — com ele eu consigo encontrar o anúncio exato com mais precisão. Se não tiver, me diga o nome do produto."
}

private fun normalizeAssistantInput(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase(Locale("pt", "BR"))
        .replace(Regex("[^a-z0-9\\s]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

private fun conversationalReply(value: String, firstName: String?): String? {
    val text = normalizeAssistantInput(value)
    val name = firstName?.trim()?.takeIf { it.isNotBlank() }?.let { ", $it" }.orEmpty()

    return when (text) {
        "oi", "ola", "opa", "bom dia", "boa tarde", "boa noite", "e ai" ->
            greetingForDevice(firstName)
        "tudo bem", "como vai", "como voce esta" ->
            "Tudo certo por aqui$name 😄 Se for sobre um produto, cole o link de afiliado do Mercado Livre para eu localizar o anúncio exato. Se não tiver, me diga o nome."
        "me ajuda", "ajuda", "preciso de ajuda" ->
            "Claro$name. Me diga o que você quer fazer. Se for encontrar ou publicar um produto, o caminho mais preciso é me enviar o link de afiliado do Mercado Livre; também consigo começar pelo nome."
        "obrigado", "obrigada", "valeu", "vlw" ->
            "Por nada$name! Quando quiser analisar outro produto, pode mandar o link de afiliado ou o nome dele."
        else -> null
    }
}

private fun looksLikeMercadoLivreLink(value: String): Boolean {
    val normalized = value.trim().lowercase(Locale.US)
    return (normalized.startsWith("http://") || normalized.startsWith("https://")) &&
        (
            normalized.contains("mercadolivre.com") ||
                normalized.contains("mercadolibre.com") ||
                normalized.contains("meli.la")
            )
}

private fun smartSearchMessage(
    response: VipAiSearchResponse,
    usedDirectLink: Boolean,
): String {
    if (response.results.isEmpty()) {
        return response.message?.takeIf(String::isNotBlank)
            ?: if (usedDirectLink) {
                "Reconheci o link, mas não consegui confirmar um anúncio ativo agora. Tente copiar novamente o link diretamente do produto no Mercado Livre."
            } else {
                "Não encontrei uma opção exata. Tente informar marca e modelo ou, para maior precisão, cole o link de afiliado do Mercado Livre."
            }
    }

    if (usedDirectLink) {
        return if (response.results.size == 1) {
            "Perfeito. Encontrei o anúncio usando o link que você enviou. Confira o produto abaixo e toque em Usar este produto se estiver correto."
        } else {
            "Consegui abrir seu link, mas ele trouxe mais de uma opção. Separei as mais próximas abaixo para você escolher o produto correto."
        }
    }

    return response.message?.takeIf(String::isNotBlank)
        ?: if (response.results.size == 1) {
            "Encontrei uma opção com preço confirmado. Confira abaixo; se quiser ainda mais precisão, você também pode me enviar o link de afiliado."
        } else {
            "Encontrei ${response.results.size} opções com preço confirmado. Escolha a correta abaixo."
        }
}

private fun chatTime(): String =
    SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(Date())

private fun compactCount(value: Int): String = when {
    value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0).replace(".0", "")
    value >= 1_000 -> String.format(Locale.US, "%.1fk", value / 1_000.0).replace(".0", "")
    else -> value.toString()
}
