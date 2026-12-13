package com.legendclub.barberia.feature.auth

import com.legendclub.barberia.ui.components.clubGlassContainerColor
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.legendclub.barberia.R
import com.legendclub.barberia.ui.theme.LocalClubColors
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal const val CURRENT_LEGAL_TERMS_VERSION = "2026-12-10-v1"

@Serializable
private data class LegalTermsDocument(
    val version: String,
    val updatedOn: String,
    val title: String,
    val summary: String,
    val sections: List<LegalTermsSection>,
    val acceptanceLabel: String,
    val continueLabel: String,
)

@Serializable
private data class LegalTermsSection(
    val title: String,
    val body: String,
)

private fun readLegalTerms(context: Context): LegalTermsDocument = context.assets
    .open("terms-es-BO.json")
    .bufferedReader()
    .use { Json.decodeFromString<LegalTermsDocument>(it.readText()) }

@Composable
fun LegalConsentScreen(onContinue: (acceptedAt: String) -> Unit) {
    val colors = LocalClubColors.current
    val context = LocalContext.current
    val document = remember(context) { readLegalTerms(context) }
    var checked by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.legend_club_bear_mark),
                    contentDescription = "LEGEND CLUB",
                    modifier = Modifier.size(48.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "LEGEND CLUB",
                        color = colors.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.5.sp,
                    )
                    Text(
                        "BARBER-SHOP · LA PAZ",
                        color = colors.muted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    "ANTES DE CONTINUAR",
                    color = colors.accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.6.sp,
                )
                Text(document.title, color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(document.summary, color = colors.muted, fontSize = 12.sp, lineHeight = 17.sp)
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .border(1.dp, colors.glassBorder, RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                color = clubGlassContainerColor(colors.glassSurface),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(15.dp),
                ) {
                    document.sections.forEach { section ->
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(section.title, color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(section.body, color = colors.muted, fontSize = 11.sp, lineHeight = 16.sp)
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Versión ${document.version} · ${document.updatedOn}",
                        color = colors.muted,
                        fontSize = 9.sp,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                        .background(Color.Transparent, RoundedCornerShape(14.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { checked = it },
                    colors = CheckboxDefaults.colors(
                        checkedColor = colors.accent,
                        checkmarkColor = colors.accentForeground,
                        uncheckedColor = colors.muted,
                    ),
                )
                Text(
                    document.acceptanceLabel,
                    color = colors.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Button(
                onClick = { onContinue(java.time.Instant.now().toString()) },
                enabled = checked,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.accentForeground,
                    disabledContainerColor = colors.raised,
                    disabledContentColor = colors.muted,
                ),
            ) {
                Text(document.continueLabel, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}
