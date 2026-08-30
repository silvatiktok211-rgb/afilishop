package com.afilishop.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import com.afilishop.app.data.VipAssistantRepository
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VipAssistantScreen(
    padding: PaddingValues,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val repository = remember { VipAssistantRepository(context) }
    val scope = rememberCoroutineScope()
    val currency = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }
    val suggestions = remember {
        listOf(
            "Celular até R$ 1.500",
            "TV 55 4K",
            "Notebook para trabalho",
            "Fone Bluetooth",
        )
    }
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
    var flowMessage by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        repository.usage().onSuccess { usage = it.usage }
    }
    DisposableEffect(repository) { onDispose { repository.close() } }

    fun runSearch(expand: Boolean = false) {
        val term = query.trim()
        if (term.length < 2 || loading) return
        loading = true
        error = null
        flowMessage = null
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
                }
                .onFailure { error = it.message ?: "Não foi possível pesquisar agora." }
            loading = false
        }
    }

    fun selectProduct(product: VipAiProduct) {
        if (loading) return
        loading = true
        error = null
        flowMessage = "Conferindo fotos, descrição e preço…"
        scope.launch {
            repository.select(product)
                .onSuccess { selection ->
                    val nextPendingId = selection.pendingId
                    if (nextPendingId.isNullOrBlank()) {
                        error = "A seleção não retornou um identificador válido."
                    } else {
                        pendingId = nextPendingId
                        selectedProduct = product
                        repository.detail(product.id, nextPendingId)
                            .onSuccess { detail ->
                                productDetail = detail
                                usage = detail.usage ?: usage
                                flowMessage = "Produto confirmado. Cole o link de afiliado deste mesmo produto."
                            }
                            .onFailure {
                                error = it.message ?: "Não consegui carregar os detalhes do produto."
                                flowMessage = null
                            }
                    }
                }
                .onFailure {
                    error = it.message ?: "Não consegui selecionar o produto."
                    flowMessage = null
                }
            loading = false
        }
    }

    fun validateAffiliate() {
        val id = pendingId ?: return
        if (affiliateUrl.isBlank() || loading) return
        loading = true
        error = null
        scope.launch {
            repository.validate(id, affiliateUrl)
                .onSuccess {
                    affiliateValidated = it.verified == true || it.affiliateVerified == true || it.ok
                    usage = it.usage ?: usage
                    flowMessage = "Link validado. Produto pronto para publicar."
                }
                .onFailure {
                    affiliateValidated = false
                    error = it.message ?: "Não consegui validar o link de afiliado."
                }
            loading = false
        }
    }

    fun publishProduct() {
        val id = pendingId ?: return
        if (!affiliateValidated || loading) return
        loading = true
        error = null
        flowMessage = "Publicando na sua vitrine…"
        scope.launch {
            repository.publish(id, affiliateUrl)
                .onSuccess {
                    publishedSlot = it.slot
                    usage = it.usage ?: usage
                    flowMessage = "Produto publicado com sucesso${it.slot?.let { slot -> " no slot $slot" }.orEmpty()}."
                }
                .onFailure {
                    flowMessage = null
                    error = it.message ?: "Não foi possível publicar o produto."
                }
            loading = false
        }
    }

    fun deleteLastPublication() {
        val slot = publishedSlot ?: return
        if (loading) return
        loading = true
        error = null
        scope.launch {
            repository.delete(slot)
                .onSuccess {
                    publishedSlot = null
                    affiliateValidated = false
                    flowMessage = "Publicação removida da sua vitrine."
                    usage = it.usage ?: usage
                }
                .onFailure { error = it.message ?: "Não foi possível excluir a publicação." }
            loading = false
        }
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                        Text("IA VIP", fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") }
                },
            )
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(
                                    "Seu assistente de produtos",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Black,
                                )
                                Text(
                                    "Pesquise, confira e publique em poucos passos.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Text(
                            "Diga o que procura com marca, modelo e faixa de preço. A IA consulta o catálogo real e ajuda a escolher.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(suggestions) { suggestion ->
                                OutlinedButton(
                                    onClick = { query = suggestion },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                                ) {
                                    Text(suggestion, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(250) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Ex.: TV Samsung 55 4K até R$ 3.000") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    minLines = 1,
                    maxLines = 3,
                    shape = RoundedCornerShape(22.dp),
                )
            }
            item {
                Button(
                    onClick = { runSearch(false) },
                    enabled = query.trim().length >= 2 && !loading,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(Icons.Default.AutoAwesome, null)
                        Text("Buscar com IA", modifier = Modifier.padding(start = 7.dp), fontWeight = FontWeight.Bold)
                    }
                }
            }

            usage?.let { currentUsage ->
                item {
                    val usageRatio = if (currentUsage.limit > 0) {
                        (currentUsage.used.toFloat() / currentUsage.limit).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Seu uso hoje", fontWeight = FontWeight.Bold)
                                Text(
                                    "${currentUsage.remaining} restantes",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { usageRatio },
                                modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                            )
                            Text(
                                "${currentUsage.used} de ${currentUsage.limit} buscas utilizadas",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(
                    visible = !flowMessage.isNullOrBlank() || !error.isNullOrBlank(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = error ?: flowMessage.orEmpty(),
                            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }

            selectedProduct?.let { product ->
                item {
                    SelectedVipProduct(
                        product = product,
                        detail = productDetail,
                        currency = currency,
                        affiliateUrl = affiliateUrl,
                        onAffiliateUrlChange = {
                            affiliateUrl = it.take(600)
                            affiliateValidated = false
                        },
                        affiliateValidated = affiliateValidated,
                        publishedSlot = publishedSlot,
                        loading = loading,
                        onValidate = ::validateAffiliate,
                        onPublish = ::publishProduct,
                        onDelete = ::deleteLastPublication,
                    )
                }
            }

            response?.message?.takeIf { it.isNotBlank() }?.let { message ->
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text(message)
                            if (response?.ok == true && response?.results?.size.orZero() < 5) {
                                OutlinedButton(
                                    onClick = { runSearch(true) },
                                    enabled = !loading,
                                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                ) { Text("Ampliar busca") }
                            }
                        }
                    }
                }
            }

            val results = response?.results.orEmpty()
            if (response?.ok == true && results.isEmpty() && response?.message.isNullOrBlank()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                        Text("Nenhum produto exato encontrado.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(results, key = { it.id }) { product ->
                VipResultCard(
                    product = product,
                    currency = currency,
                    selected = selectedProduct?.id == product.id,
                    onOpen = {
                        product.permalink?.takeIf { it.isNotBlank() }?.let { url ->
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        }
                    },
                    onSelect = { selectProduct(product) },
                )
            }
        }
    }
}

@Composable
private fun SelectedVipProduct(
    product: VipAiProduct,
    detail: VipAiActionResponse?,
    currency: NumberFormat,
    affiliateUrl: String,
    onAffiliateUrlChange: (String) -> Unit,
    affiliateValidated: Boolean,
    publishedSlot: Int?,
    loading: Boolean,
    onValidate: () -> Unit,
    onPublish: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 520f),
        ),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                Text("Produto selecionado", fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
            }
            Text(detail?.title ?: product.title, fontWeight = FontWeight.SemiBold)
            Text(
                if ((detail?.price ?: product.price) > 0) currency.format(detail?.price ?: product.price)
                else "Preço a confirmar",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.ExtraBold,
            )
            detail?.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, maxLines = 4, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedTextField(
                value = affiliateUrl,
                onValueChange = onAffiliateUrlChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Link de afiliado deste produto") },
                singleLine = true,
            )
            OutlinedButton(
                onClick = onValidate,
                enabled = affiliateUrl.startsWith("http") && !loading && publishedSlot == null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (affiliateValidated) "Link validado" else "Validar") }
            Button(
                onClick = onPublish,
                enabled = affiliateValidated && !loading && publishedSlot == null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Publicar") }
            publishedSlot?.let { slot ->
                Text("✅ Publicado no slot $slot", color = Color(0xFF15803D), fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = onDelete, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Delete, null)
                    Text("Excluir publicação", modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun VipResultCard(
    product: VipAiProduct,
    currency: NumberFormat,
    selected: Boolean,
    onOpen: () -> Unit,
    onSelect: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(Modifier.padding(14.dp)) {
            product.thumbnail?.takeIf { it.isNotBlank() }?.let { image ->
                AsyncImage(
                    model = image,
                    contentDescription = product.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentScale = ContentScale.Fit,
                )
            }
            Text(
                product.title,
                fontWeight = FontWeight.Bold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
            )
            product.originalPrice?.takeIf { it > product.price && product.price > 0 }?.let {
                Text(
                    currency.format(it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textDecoration = TextDecoration.LineThrough,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            Text(
                if (product.price > 0) currency.format(product.price) else "Preço a confirmar",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.ExtraBold,
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (product.freeShipping) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocalShipping, null, tint = Color(0xFF15803D))
                        Text("Frete grátis", color = Color(0xFF15803D), modifier = Modifier.padding(start = 4.dp))
                    }
                }
                product.rating?.let { rating ->
                    Text("★ ${String.format(Locale("pt", "BR"), "%.1f", rating)}")
                }
            }
            product.seller?.takeIf { it.isNotBlank() }?.let {
                Text(
                    "Vendedor: $it",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onOpen, enabled = !product.permalink.isNullOrBlank(), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.OpenInNew, null)
                    Text("Ver anúncio", modifier = Modifier.padding(start = 5.dp))
                }
                Button(onClick = onSelect, modifier = Modifier.weight(1f)) {
                    Text(if (selected) "Selecionado" else "Selecionar produto")
                }
            }
        }
    }
}

private fun Int?.orZero(): Int = this ?: 0
