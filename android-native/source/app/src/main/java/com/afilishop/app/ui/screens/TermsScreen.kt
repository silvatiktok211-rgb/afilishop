package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TermsScreen(padding: PaddingValues, onBack: () -> Unit) {
    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = { Text("Termos de Uso", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") }
                },
            )
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                Term(
                    Icons.Default.Shield,
                    "1. Aceitação dos Termos",
                    "Ao acessar e usar a AfiliShop, você concorda em cumprir estes termos. Se não concordar, não utilize o serviço. O aplicativo atua como agregador de ofertas de terceiros.",
                )
            }
            item {
                Term(
                    Icons.Default.Person,
                    "2. Responsabilidade do Usuário",
                    "Você é responsável por sua conta e pelo conteúdo que publica. Não são permitidos golpes, spam, assédio, nudez, exploração, violência, discurso de ódio, violação de direitos autorais ou atividades ilegais. Vídeos e comentários podem ser denunciados e removidos após moderação.",
                )
            }
            item {
                Term(
                    Icons.Default.Warning,
                    "3. Links de Terceiros e Afiliados",
                    "A AfiliShop contém links para lojas externas. Ao abrir uma oferta, você estará sujeito aos termos da loja de destino. Podemos receber comissão pelas compras realizadas através desses links.",
                )
            }
            item {
                Term(
                    Icons.Default.Lock,
                    "4. Privacidade de Dados",
                    "Usamos dados de conta, perfil, publicações, interações e dispositivo para operar e proteger o serviço. Para recursos 18+, podemos usar a data de nascimento declarada e sinais de idade fornecidos pelo Google Play exclusivamente para segurança, conformidade e controle de acesso. Esses sinais não são usados para anúncios, marketing, ranking ou recomendação e armazenamos apenas o mínimo necessário sobre o estado de verificação. Seus dados não são vendidos. Você controla status de atividade, notificações e contas bloqueadas e pode excluir a conta em Conta e segurança.",
                )
            }
            item {
                Term(
                    Icons.Default.Gavel,
                    "5. Segurança da Comunidade",
                    "Os recursos sociais, de criador, afiliados e financeiros do AfiliShop são destinados a pessoas com 18 anos ou mais e podem exigir confirmação de idade. Use o menu de cada vídeo ou comentário para denunciar conteúdo e bloquear contas. Ao excluir uma conversa da sua caixa, ela deixa de aparecer para você, mas isso não apaga automaticamente a cópia do outro participante. Mensagens ou conteúdos denunciados, ou registros necessários para segurança, prevenção de abuso e cumprimento de obrigações, podem ser preservados pelo período necessário, com acesso restrito a pessoas autorizadas. Denúncias abusivas também podem ser revisadas.",
                )
            }
            item {
                Term(
                    Icons.Default.Gavel,
                    "6. Limitação de Responsabilidade",
                    "Os preços dependem de fontes externas e podem mudar. A AfiliShop não se responsabiliza por perdas decorrentes de compras realizadas em sites de terceiros.",
                )
            }
            item {
                Text(
                    "Última atualização: 5 de outubro de 2026",
                    modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Term(icon: ImageVector, title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Text(body, style = MaterialTheme.typography.bodyMedium)
    }
}
