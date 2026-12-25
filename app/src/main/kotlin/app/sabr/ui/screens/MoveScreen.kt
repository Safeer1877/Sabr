package app.sabr.ui.screens

import android.app.Application
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sabr.R
import app.sabr.appContainer
import app.sabr.core.move.MoveFile
import app.sabr.move.MoveResult
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.ChoicePills
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.fieldColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** What the page says about the file, and nothing before the user did anything. */
data class MoveState(val isBusy: Boolean = false, val result: MoveResult? = null)

/** The work goes on when the phone is turned, and the password is forgotten with the page. */
class MoveViewModel(application: Application) : AndroidViewModel(application) {

    private val mover = application.appContainer.mover
    private val mutableState = MutableStateFlow(MoveState())
    val state = mutableState.asStateFlow()

    /** Kept while the phone's own chooser is open, and never written anywhere. */
    var password by mutableStateOf("")
        private set

    fun type(next: String) {
        password = next
        mutableState.value = mutableState.value.copy(result = null)
    }

    fun write(to: Uri) = work { mover.write(to, password) }

    fun open(from: Uri) = work { mover.open(from, password) }

    /** A page that was closed by the system while the chooser was open no longer knows the password. */
    private fun work(work: suspend () -> MoveResult) {
        if (mutableState.value.isBusy) return
        if (!password.isLongEnough()) return mutableState.update { MoveState(result = MoveResult.FAILED) }
        mutableState.value = MoveState(isBusy = true)
        viewModelScope.launch {
            val result = work()
            if (result == MoveResult.WRITTEN || result == MoveResult.JOINED) password = ""
            mutableState.value = MoveState(result = result)
        }
    }
}

/** Finds where the file goes or comes from with the phone's own chooser, so Sabr needs no permission. */
@Composable
fun MoveScreen(onBack: () -> Unit, model: MoveViewModel = viewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val write = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(FILE)) { place ->
        place?.let(model::write)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { place ->
        place?.let(model::open)
    }
    MovePage(
        state,
        model.password,
        MoveActions(
            onPassword = model::type,
            onWrite = { write.launch("sabr-${LocalDate.now()}.sabr") },
            onOpen = { open.launch(arrayOf("*/*")) },
            onBack = {
                model.type("")
                onBack()
            },
        ),
    )
}

class MoveActions(
    val onPassword: (String) -> Unit = {},
    val onWrite: () -> Unit = {},
    val onOpen: () -> Unit = {},
    val onBack: () -> Unit = {},
)

/** One question first, which phone this is, and then one field and one button. */
@Composable
fun MovePage(state: MoveState, password: String, actions: MoveActions) {
    var isNew by rememberSaveable { mutableStateOf(false) }
    val wide = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm)
    BackHandler(onBack = actions.onBack)
    KeepOutOfPictures()
    ScreenColumn {
        ScreenHeader(stringResource(R.string.move_title), actions.onBack)
        Paragraph(stringResource(R.string.move_intro))
        ChoicePills(
            options = listOf(false, true),
            selected = isNew,
            label = { stringResource(if (it) R.string.move_to else R.string.move_from) },
            onSelect = {
                isNew = it
                actions.onPassword(password)
            },
        )
        PasswordField(password, isWrong = state.result == MoveResult.WRONG_PASSWORD, isNew, actions.onPassword)
        PrimaryButton(
            stringResource(if (isNew) R.string.move_open else R.string.move_write),
            if (isNew) actions.onOpen else actions.onWrite,
            wide,
            enabled = !state.isBusy && password.isLongEnough(),
        )
        state.words()?.let {
            Notice(stringResource(it), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        SectionTitle(stringResource(R.string.move_what))
        Paragraph(stringResource(R.string.move_what_detail))
        Paragraph(stringResource(R.string.move_what_stays))
    }
}

@Composable
private fun PasswordField(password: String, isWrong: Boolean, isNew: Boolean, onPassword: (String) -> Unit) {
    var isShown by rememberSaveable { mutableStateOf(false) }
    TextField(
        value = password,
        onValueChange = onPassword,
        label = { Text(stringResource(R.string.move_password)) },
        singleLine = true,
        isError = isWrong,
        textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
        supportingText = if (isNew) {
            null
        } else {
            ({ Text(stringResource(R.string.move_password_detail, MoveFile.SHORTEST_PASSWORD)) })
        },
        visualTransformation = if (isShown) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
        shape = MaterialTheme.shapes.medium,
        colors = fieldColors(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            .testTag(TestTags.MOVE_PASSWORD),
    )
    SwitchRow(
        title = stringResource(R.string.move_password_show),
        detail = "",
        checked = isShown,
        onCheckedChange = { isShown = it },
    )
}

private fun String.isLongEnough() = trim().length >= MoveFile.SHORTEST_PASSWORD

private fun MoveState.words(): Int? = when {
    isBusy -> R.string.move_busy
    else -> when (result) {
        null -> null
        MoveResult.WRITTEN -> R.string.move_written
        MoveResult.JOINED -> R.string.move_joined
        MoveResult.WRONG_PASSWORD -> R.string.move_wrong
        MoveResult.UNKNOWN -> R.string.move_unknown
        MoveResult.FAILED -> R.string.move_failed
    }
}

/** Belongs to no app, so the phone offers to save it anywhere. */
private const val FILE = "application/octet-stream"
