package app.sabr.ui.screens

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import app.sabr.R
import app.sabr.core.protection.AllyLock
import app.sabr.ui.Spacing
import app.sabr.ui.design.GlassButton
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.SculptedText
import app.sabr.ui.design.glassFieldColors

/** Sets up or removes the trusted person's code. The code is shown once and never stored. */
@Composable
fun AllyScreen(hasAlly: Boolean, onSetCode: (String) -> Unit, onRemove: () -> Unit, onBack: () -> Unit) {
    var code by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val wide = Modifier
        .fillMaxWidth()
        .padding(horizontal = Spacing.md, vertical = Spacing.sm)
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.ally_title), onBack)
        val newCode = code
        when {
            newCode != null -> {
                Paragraph(stringResource(R.string.ally_code_intro))
                SculptedText(newCode, MaterialTheme.typography.displayMedium.copy(textAlign = TextAlign.Center), wide)
                PrimaryButton(
                    stringResource(R.string.ally_share),
                    onClick = { context.shareCode(newCode) },
                    modifier = wide,
                )
                GlassButton(
                    text = stringResource(R.string.ally_code_given),
                    onClick = {
                        onSetCode(newCode)
                        code = null
                        onBack()
                    },
                    modifier = wide,
                )
                Paragraph(stringResource(R.string.ally_code_note))
            }
            hasAlly -> {
                Paragraph(stringResource(R.string.ally_on))
                GlassButton(stringResource(R.string.ally_remove), onClick = onRemove, modifier = wide)
            }
            else -> {
                Paragraph(stringResource(R.string.ally_intro))
                GlassGroup {
                    FactRow(Icons.Filled.Person, stringResource(R.string.ally_fact_person))
                    GroupDivider()
                    FactRow(Icons.Filled.Lock, stringResource(R.string.ally_fact_privacy))
                    GroupDivider()
                    FactRow(Icons.Filled.DateRange, stringResource(R.string.ally_fact_wait))
                }
                PrimaryButton(
                    stringResource(R.string.ally_create),
                    onClick = { code = AllyLock.newCode() },
                    modifier = wide,
                )
            }
        }
    }
}

/** Shown when a change would weaken protection and a trusted person holds the code. */
@Composable
fun AllyGateScreen(isWrong: Boolean, onCode: (String) -> Unit, onLongWait: () -> Unit, onBack: () -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    val wide = Modifier
        .fillMaxWidth()
        .padding(horizontal = Spacing.md, vertical = Spacing.sm)
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.ally_gate_title), onBack)
        Paragraph(stringResource(R.string.ally_gate_intro))
        OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            label = { Text(stringResource(R.string.ally_gate_field)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
            ),
            isError = isWrong,
            supportingText = if (isWrong) ({ Text(stringResource(R.string.ally_gate_wrong)) }) else null,
            shape = MaterialTheme.shapes.medium,
            colors = glassFieldColors(),
            modifier = wide,
        )
        PrimaryButton(
            stringResource(R.string.ally_gate_use),
            onClick = { onCode(code) },
            enabled = code.isNotBlank(),
            modifier = wide,
        )
        SectionTitle(stringResource(R.string.ally_gate_without))
        Paragraph(stringResource(R.string.ally_gate_wait_detail))
        GlassButton(stringResource(R.string.ally_gate_wait), onClick = onLongWait, modifier = wide)
        GlassButton(stringResource(R.string.cooldown_stay), onClick = onBack, modifier = wide)
    }
}

private fun Context.shareCode(code: String) = shareText(getString(R.string.ally_share_text, code))

internal fun Context.shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    openFirstAvailable(listOf(Intent.createChooser(send, null)))
}
