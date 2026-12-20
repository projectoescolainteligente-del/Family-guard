package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

enum class LegalDocType {
    PRIVACY,
    TERMS
}

private data class LegalSection(
    val title: String,
    val body: String
)

@Composable
fun LegalDocDialog(
    docType: LegalDocType,
    onDismiss: () -> Unit
) {
    val isPrivacy = docType == LegalDocType.PRIVACY
    val title = if (isPrivacy) "Política de Privacidade" else "Termos de Utilização"
    val subtitle = if (isPrivacy) {
        "Actualizada para o Family Guard (Moçambique) • Transparência e protecção familiar"
    } else {
        "Condições de utilização, subscrição mensal e regras anti-abuso"
    }
    val sections = if (isPrivacy) privacySections else termsSections

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .testTag(if (isPrivacy) "privacy_policy_dialog" else "terms_dialog"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (isPrivacy) Icons.Rounded.PrivacyTip else Icons.Rounded.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                Spacer(Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    sections.forEach { section ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = section.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = section.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = MaterialTheme.typography.bodyMedium.lineHeight
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                Spacer(Modifier.height(12.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("legal_doc_close_button")
                ) {
                    Text("Fechar", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private val privacySections = listOf(
    LegalSection(
        title = "1. Finalidade e consentimento explícito",
        body = "O Family Guard foi concebido exclusivamente para supervisão parental transparente entre pais ou encarregados de educação e os seus filhos. As funcionalidades de localização, notificações, chamadas e tempo de ecrã apenas operam após autorização explícita no dispositivo da criança."
    ),
    LegalSection(
        title = "2. Dados recolhidos",
        body = "• Dados da conta Google: nome, email e identificador único para autenticação segura.\n• Dispositivo da criança (apenas quando emparelhado e autorizado): nível de bateria, modelo do aparelho, localização GPS aproximada/actual, zonas seguras, tempo de ecrã por aplicação, registo de chamadas e notificações visíveis na barra.\n• Protecção de dados sensíveis: códigos OTP, PINs e conteúdos bancários são filtrados localmente antes do envio."
    ),
    LegalSection(
        title = "3. Identificador técnico do teste gratuito (5 dias)",
        body = "Para impedir a reutilização abusiva do teste gratuito de 5 dias através do encerramento de sessão, limpeza de dados ou criação de novos emails, geramos um código cifrado (hash SHA-256) a partir do identificador do dispositivo. O identificador bruto nunca é armazenado nem partilhado."
    ),
    LegalSection(
        title = "4. Armazenamento e terceiros",
        body = "Não vendemos nem partilhamos os seus dados pessoais para fins publicitários. Os dados são armazenados de forma segura no Google Firebase (Authentication e Cloud Firestore) com regras de acesso restritas à sua família. Os pedidos de subscrição são processados através do serviço de facturação configurado para o plano individual."
    ),
    LegalSection(
        title = "5. Eliminação de conta e retenção",
        body = "Pode eliminar a sua conta e os seus dados pessoais directamente em Definições > Eliminar conta e dados. Para fins de segurança anti-abuso e auditoria legal, permanecem preservados apenas o registo cifrado de utilização do teste gratuito de 5 dias neste dispositivo e eventuais comprovativos históricos de pagamento."
    ),
    LegalSection(
        title = "6. Contacto",
        body = "Para dúvidas sobre privacidade, correcção ou eliminação de dados, contacte a administração do Family Guard através do email: masquil0000@gmail.com."
    )
)

private val termsSections = listOf(
    LegalSection(
        title = "1. Aceitação e utilização responsável",
        body = "Ao iniciar sessão no Family Guard, concorda em utilizar a aplicação exclusivamente para a protecção legal e transparente de menores sob a sua responsabilidade parental ou tutela. É proibido instalar ou emparelhar a aplicação no telemóvel de terceiros adultos sem consentimento informado."
    ),
    LegalSection(
        title = "2. Período de teste gratuito",
        body = "Cada dispositivo tem direito a um único período de teste gratuito de 5 dias, associado ao registo cifrado do aparelho. Terminar sessão, limpar os dados da aplicação ou iniciar sessão com outro email no mesmo telemóvel não reinicia o prazo de teste."
    ),
    LegalSection(
        title = "3. Subscrição e pagamentos",
        body = "Após os 5 dias gratuitos, a continuidade do acesso ao painel de notificações e funcionalidades completas requer o plano individual de 200 MZN por 30 dias (planId: individual_200mzn_30d). A activação ocorre apenas após confirmação válida do pagamento no servidor."
    ),
    LegalSection(
        title = "4. Permissões do sistema e limitações",
        body = "A leitura de notificações, chamadas, localização e tempo de ecrã depende das permissões concedidas nas definições do Android e da estabilidade da ligação à Internet. A aplicação pode funcionar em segundo plano conforme as optimizações de bateria do fabricante do telemóvel."
    ),
    LegalSection(
        title = "5. Suspensão e eliminação de conta",
        body = "Contas que violem estes termos, tentem contornar limites de subscrição ou comprometam a segurança da plataforma podem ser suspensas. O utilizador pode terminar sessão ou eliminar a sua conta a qualquer momento em Definições."
    ),
    LegalSection(
        title = "6. Suporte",
        body = "Questões técnicas, pagamentos ou suporte familiar devem ser encaminhados para: masquil0000@gmail.com."
    )
)
