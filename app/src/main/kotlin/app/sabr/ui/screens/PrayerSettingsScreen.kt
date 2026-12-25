package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import app.sabr.R
import app.sabr.core.prayer.AsrRule
import app.sabr.core.prayer.City
import app.sabr.core.prayer.PrayerMethod
import app.sabr.core.prayer.PrayerName
import app.sabr.core.prayer.PrayerSettings
import app.sabr.prayer.PrayerStore
import app.sabr.prayer.WhereIAm
import app.sabr.prayer.label
import app.sabr.ui.Destination
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.ChoicePills
import app.sabr.ui.design.QuietButton
import app.sabr.ui.design.fieldColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.TimeZone
import kotlin.math.round

@Composable
fun PrayerSettingsScreen(
    settings: PrayerSettings,
    onSave: (PrayerSettings) -> Unit,
    onNavigate: (Destination) -> Unit,
) {
    val onBack = { onNavigate(Destination.PRAYER) }
    // The method in use comes first, so it is always in view.
    val methods = remember { listOf(settings.method) + (PrayerMethod.entries - settings.method) }
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.prayer_settings), onBack)
        RowGroup {
            SettingRow(
                title = stringResource(R.string.city_title),
                detail = settings.city.describe(),
                onClick = { onNavigate(Destination.CITY) },
                trailing = { Chevron() },
            )
            SettingRow(
                title = stringResource(R.string.mosque_title),
                detail = stringResource(R.string.mosque_row),
                onClick = { onNavigate(Destination.MOSQUE) },
                trailing = { Chevron() },
            )
        }
        SectionTitle(stringResource(R.string.prayer_method))
        Paragraph(stringResource(R.string.prayer_method_detail))
        RowGroup {
            ChoicePills(methods, settings.method, {
                stringResource(it.label())
            }, { onSave(settings.copy(method = it)) })
        }
        SectionTitle(stringResource(R.string.prayer_asr_rule))
        RowGroup {
            ChoicePills(
                AsrRule.entries,
                settings.asrRule,
                { stringResource(it.label()) },
                { onSave(settings.copy(asrRule = it)) },
            )
        }
        SectionTitle(stringResource(R.string.prayer_adjust))
        Paragraph(stringResource(R.string.prayer_adjust_detail))
        RowGroup {
            PrayerName.entries.filter { it.isPrayer }.forEachIndexed { index, name ->
                AdjustRow(name, settings.adjustments[name] ?: 0) {
                    onSave(settings.copy(adjustments = settings.adjustments + (name to it)))
                }
            }
        }
    }
}

@Composable
private fun AdjustRow(name: PrayerName, minutes: Int, onChange: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(name.label()), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        QuietButton(
            stringResource(R.string.minus_one),
            onClick = { onChange((minutes - 1).coerceAtLeast(-MAX_ADJUSTMENT)) },
        )
        Text(stringResource(R.string.strength_cooldown_minutes, minutes), style = MaterialTheme.typography.bodyLarge)
        QuietButton(
            stringResource(R.string.plus_one),
            onClick = { onChange((minutes + 1).coerceAtMost(MAX_ADJUSTMENT)) },
        )
    }
}

/** Finds the user's city by name, offline. Offers the big cities in the phone's time zone first. */
@Composable
fun CityScreen(store: PrayerStore, onPick: (City) -> Unit, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val results by produceState(emptyList<City>(), query) {
        value = withContext(Dispatchers.IO) {
            if (query.isBlank()) store.cities.inTimeZone(TimeZone.getDefault().id) else store.cities.search(query)
        }
    }
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.city_title), onBack)
        HereRow(store, onPick)
        Paragraph(stringResource(R.string.city_intro))
        TextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.city_field)) },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            colors = fieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
                .testTag(TestTags.CITY_FIELD),
        )
        if (results.isNotEmpty()) {
            RowGroup {
                results.forEachIndexed { index, city ->
                    SettingRow(
                        title = city.name,
                        detail = city.country(),
                        onClick = { onPick(city) },
                        trailing = { Chevron() },
                    )
                }
            }
        }
        Paragraph(stringResource(R.string.city_credit))
    }
}

/** Lets the phone find the city, for those who live in a place too small for the list. */
@Composable
private fun HereRow(store: PrayerStore, onPick: (City) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val whereIAm = remember { WhereIAm(context.applicationContext) }
    var isLooking by remember { mutableStateOf(false) }
    var hasFailed by rememberSaveable { mutableStateOf(false) }
    val look = {
        isLooking = true
        scope.launch {
            val found = whereIAm.find()?.let { here ->
                withContext(Dispatchers.IO) { store.cities.nearest(here.latitude, here.longitude) }
                    ?.copy(latitude = here.latitude.roughly(), longitude = here.longitude.roughly())
            }
            isLooking = false
            hasFailed = found == null
            found?.let(onPick)
        }
        Unit
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) look() else hasFailed = true
    }
    SettingRow(
        title = stringResource(if (isLooking) R.string.city_here_looking else R.string.city_here),
        detail = stringResource(if (hasFailed) R.string.city_here_failed else R.string.city_here_detail),
        onClick = {
            if (whereIAm.isAllowed) look() else ask.launch(WhereIAm.PERMISSION)
        },
        leading = { RowIcon(Icons.Filled.LocationOn) },
    )
}

/** To about a kilometre, which moves no prayer by more than a few seconds. */
private fun Double.roughly(): Double = round(this * ROUGHLY) / ROUGHLY

private const val ROUGHLY = 100.0

internal fun City.country(): String = Locale.Builder().setRegion(countryCode).build().displayCountry

private fun City.describe(): String = "$name, ${country()}"

private const val MAX_ADJUSTMENT = 30
