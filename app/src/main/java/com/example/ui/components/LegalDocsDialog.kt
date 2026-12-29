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
    val body: String,
    val highlighted: Boolean = false
)

@Composable
fun LegalDocDialog(
    docType: LegalDocType,
    onDismiss: () -> Unit
) {
    val isPrivacy = docType == LegalDocType.PRIVACY
    val title = if (isPrivacy) "Política de Privacidade" else "Termos de Utilização"
    val subtitle = if (isPrivacy) {
        "Actualizada para o Family Guard (Moçambique) • Transparência, dados e responsabilidades"
    } else {
        "Condições de utilização, subscrição mensal e isenção de responsabilidade por mau uso"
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
                        .heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    sections.forEach { section ->
                        if (section.highlighted) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = section.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = section.body,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        lineHeight = MaterialTheme.typography.bodyMedium.lineHeight
                                    )
                                }
                            }
                        } else {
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
                    Text("Li e compreendi", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private val privacySections = listOf(
    LegalSection(
        title = "1. Finalidade e consentimento explícito",
        body = "O Family Guard foi concebido exclusivamente para protecção e supervisão parental legítima e transparente de menores sob responsabilidade legal dos pais ou encarregados de educação. A captura de notificações, chamadas, localização e tempo de ecrã apenas funciona após activação explícita das permissões no próprio telemóvel vinculado."
    ),
    LegalSection(
        title = "2. Dados recolhidos e filtragem",
        body = "• Conta Google: nome, email e identificador único para início de sessão seguro.\n• Telemóvel vinculado (apenas após emparelhamento e permissão): modelo, bateria, estado de ligação, localização GPS, zonas seguras, tempo de ecrã por aplicação, registo de chamadas e notificações apresentadas na barra do Android.\n• Filtragem automática de privacidade: códigos OTP/2FA, senhas e dados bancários são mascarados localmente antes de qualquer envio.\n• Histórico offline: enquanto o telemóvel estiver sem Internet, os eventos ficam guardados apenas no armazenamento local cifrado do sistema até sincronizarem."
    ),
    LegalSection(
        title = "3. Controlo pelo encarregado",
        body = "O encarregado pode activar ou desactivar a visualização das notificações de cada aplicação directamente no painel, gerir zonas seguras e autorizar ou recusar a análise inteligente de relatórios."
    ),
    LegalSection(
        title = "4. Identificador técnico do teste gratuito (5 dias)",
        body = "Para impedir a reutilização abusiva do teste gratuito de 5 dias através do encerramento de sessão, limpeza de dados ou criação de novos emails, geramos um código cifrado (hash SHA-256) a partir do identificador do dispositivo. O identificador bruto nunca é armazenado nem partilhado."
    ),
    LegalSection(
        title = "5. Armazenamento e terceiros",
        body = "Não vendemos nem partilhamos dados pessoais para fins publicitários. Os dados da família são guardados no Google Firebase (Authentication e Cloud Firestore) com regras de acesso restritas à conta familiar. Pedidos de subscrição são processados apenas através do serviço de facturação configurado."
    ),
    LegalSection(
        title = "6. Uso legítimo e isenção de responsabilidade do criador",
        body = "O criador/programador disponibiliza o Family Guard apenas como ferramenta tecnológica de protecção familiar e não controla, não vigia e não valida a relação legal ou o consentimento em cada dispositivo. É expressamente proibido utilizar a aplicação para espiar, vigiar, perseguir ou recolher dados de adultos ou terceiros sem autorização legal e consentimento informado. O criador fica totalmente isento de qualquer responsabilidade civil, criminal, administrativa ou financeira resultante de mau uso, instalação não autorizada, partilha indevida de dados ou violação da privacidade e das leis aplicáveis. Toda a responsabilidade recai exclusivamente sobre o titular da conta que instala, emparelha e utiliza a aplicação.",
        highlighted = true
    ),
    LegalSection(
        title = "7. Eliminação de conta e retenção",
        body = "Pode eliminar a sua conta e os seus dados pessoais directamente em Definições > Eliminar conta e dados. Para fins de segurança anti-abuso e auditoria legal, permanecem preservados apenas o registo cifrado de utilização do teste gratuito de 5 dias neste dispositivo e eventuais comprovativos históricos de pagamento."
    ),
    LegalSection(
        title = "8. Contacto",
        body = "Para dúvidas sobre privacidade, correcção ou eliminação de dados, contacte a administração do Family Guard através do email: masquil0000@gmail.com."
    )
)

private val termsSections = listOf(
    LegalSection(
        title = "1. Aceitação e uso autorizado",
        body = "Ao criar conta, emparelhar um dispositivo ou utilizar o Family Guard, concorda integralmente com estes Termos e declara ser o pai, mãe ou encarregado legal do menor supervisionado (ou possuir autorização legal expressa). É estritamente proibido instalar, emparelhar ou utilizar a aplicação em telemóveis de terceiros ou adultos sem consentimento informado, bem como para perseguição, espionagem, assédio, fraude ou qualquer finalidade ilegal."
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
        title = "4. Permissões do sistema e limitações técnicas",
        body = "A recolha de notificações, chamadas, localização e tempo de ecrã depende das permissões concedidas nas definições do Android, da qualidade da ligação à Internet e das políticas de poupança de bateria de cada fabricante. A aplicação é fornecida «tal como está», sem garantia de disponibilidade ininterrupta."
    ),
    LegalSection(
        title = "5. Isenção de responsabilidade por mau uso",
        body = "O criador/programador não tem acesso ao uso individual feito em cada dispositivo nem consegue verificar a autoridade parental ou o consentimento de terceiros. Por isso, o criador fica expressamente e totalmente isento de qualquer responsabilidade civil, penal, administrativa ou indemnizatória por danos directos, indirectos ou morais decorrentes de mau uso, nomeadamente:\n• instalação ou monitorização sem autorização legal ou consentimento;\n• violação de privacidade, sigilo das comunicações ou leis de protecção de dados;\n• perda, fuga ou partilha indevida da senha parental ou do acesso à conta;\n• conflitos familiares, laborais ou judiciais envolvendo a aplicação.\nO utilizador assume inteira e exclusiva responsabilidade legal por todo o uso dado ao Family Guard e compromete-se a cumprir as leis de Moçambique e do país onde utiliza o serviço.",
        highlighted = true
    ),
    LegalSection(
        title = "6. Suspensão e eliminação de conta",
        body = "Contas que violem estes termos, utilizem a aplicação de forma abusiva/ilegal, tentem contornar limites de subscrição ou comprometam a segurança da plataforma podem ser suspensas imediatamente sem aviso prévio. O utilizador pode terminar sessão ou eliminar a sua conta a qualquer momento em Definições."
    ),
    LegalSection(
        title = "7. Suporte",
        body = "Questões técnicas, pagamentos ou suporte familiar devem ser encaminhados para: masquil0000@gmail.com."
    )
)
