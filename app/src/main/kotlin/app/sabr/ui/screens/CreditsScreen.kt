package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.sabr.R

/** Whose work Sabr stands on, and under which licences. The text ships in one plain file. */
@Composable
fun CreditsScreen(credits: String, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.credits_title), onBack)
        credits.trim().split("\n\n").forEach { Paragraph(it) }
    }
}
