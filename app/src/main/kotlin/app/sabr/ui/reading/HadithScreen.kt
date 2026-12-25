package app.sabr.ui.reading

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.sabr.R
import app.sabr.core.practice.Practice
import app.sabr.ui.Spacing
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.screens.PlacePage
import app.sabr.ui.screens.placeTop
import app.sabr.ui.window.StageSpace

class HadithActions(val onAsk: () -> Unit = {}, val onKept: () -> Unit = {})

/** The place of the hadiths, under its lamp. */
@Composable
fun HadithScreen(practice: Practice, actions: HadithActions, scroll: ScrollState = rememberScrollState()) {
    PlacePage(scroll) {
        StageSpace(above = placeTop())
        PrimaryButton(stringResource(R.string.ask_title), actions.onAsk, Modifier.fillMaxWidth().padding(Spacing.lg))
    }
}
