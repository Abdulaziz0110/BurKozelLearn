package uz.burkozel.pro.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.burkozel.pro.BuildConfig
import uz.burkozel.pro.R
import uz.burkozel.pro.data.UpdateState
import uz.burkozel.pro.ui.LocalApp
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.online.NameSheet
import uz.burkozel.pro.ui.online.rememberSendApp
import uz.burkozel.pro.ui.parts.BigButton
import uz.burkozel.pro.ui.parts.BottomSheet
import uz.burkozel.pro.ui.parts.Choice
import uz.burkozel.pro.ui.parts.Divider
import uz.burkozel.pro.ui.parts.Head
import uz.burkozel.pro.ui.parts.LinkRow
import uz.burkozel.pro.ui.parts.Meter
import uz.burkozel.pro.ui.parts.Page
import uz.burkozel.pro.ui.parts.Pic
import uz.burkozel.pro.ui.parts.Scroll
import uz.burkozel.pro.ui.parts.Slip
import uz.burkozel.pro.ui.parts.Toggle

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val app = LocalApp.current
    val context = LocalContext.current
    val l = look
    val o by app.prefs.options.collectAsStateWithLifecycle()
    val update by app.updater.state.collectAsStateWithLifecycle()
    var naming by rememberSaveable { mutableStateOf(false) }
    var news by rememberSaveable { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        Page(stringResource(R.string.settings_title), onBack) {
            Scroll {
                Slip {
                    LinkRow(stringResource(R.string.name_label), { naming = true }, icon = R.drawable.ic_users, value = o.name.ifEmpty { stringResource(R.string.dash) })
                    Divider()
                    LinkRow(stringResource(R.string.send_app), rememberSendApp(), icon = R.drawable.ic_share, next = false)
                }
                Slip {
                    Toggle(stringResource(R.string.set_sound), o.sound, { v -> app.prefs.change { it.copy(sound = v) } }, icon = if (o.sound) R.drawable.ic_sound else R.drawable.ic_mute)
                    Divider()
                    Toggle(stringResource(R.string.set_vibration), o.vibration, { v -> app.prefs.change { it.copy(vibration = v) } }, icon = R.drawable.ic_vibrate)
                }
                Slip {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Labelled(R.drawable.ic_bolt, stringResource(R.string.set_speed))
                        Choice(listOf(R.string.speed_slow, R.string.speed_normal, R.string.speed_fast).map { stringResource(it) }, o.speed, { v -> app.prefs.change { it.copy(speed = v) } })
                        Labelled(R.drawable.ic_moon, stringResource(R.string.set_theme))
                        Choice(listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark).map { stringResource(it) }, o.theme, { v -> app.prefs.change { it.copy(theme = v) } })
                    }
                }
                UpdateBanner()
                Slip {
                    LinkRow(stringResource(R.string.up_check), { app.updater.check(true) }, icon = R.drawable.ic_download, value = if (shows(update)) "" else updateText(update) ?: "", next = false)
                    Divider()
                    LinkRow(stringResource(R.string.news_title), { news = true }, icon = R.drawable.ic_notebook)
                    Divider()
                    LinkRow(stringResource(if (copied) R.string.copied else R.string.copy_problem), {
                        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Burkozel", app.report()))
                        copied = true
                    }, icon = if (copied) R.drawable.ic_check else R.drawable.ic_bug, next = false)
                }
                Text(stringResource(R.string.version, BuildConfig.VERSION_NAME), color = l.inkSoft, style = Words.small)
            }
        }
        NameSheet(naming, { naming = false }) { naming = false }
        NewsSheet(news, remember { app.readNews() }) { news = false }
    }
}

@Composable
private fun Labelled(icon: Int, text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Pic(icon, 24.dp, look.anorText)
    Text(text, color = look.ink, style = Words.body)
}

/** What is new; shown by itself once after an update. */
@Composable
fun NewsSheet(open: Boolean, lines: List<String>, onClose: () -> Unit) = BottomSheet(open, onClose) {
    Head(stringResource(R.string.news_title))
    for (line in lines) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Pic(R.drawable.ic_check, 22.dp, look.good, Modifier.padding(top = 2.dp))
        Text(line, Modifier.weight(1f), look.ink, style = Words.body)
    }
    BigButton(stringResource(R.string.news_ok), onClose, Modifier.fillMaxWidth().padding(top = 4.dp))
}

/** Words for the state of the update, null when there is nothing to say. */
@Composable
fun updateText(s: UpdateState): String? = when (s) {
    UpdateState.Idle -> null
    UpdateState.Checking -> stringResource(R.string.up_checking)
    UpdateState.UpToDate -> stringResource(R.string.up_latest)
    is UpdateState.Available -> stringResource(R.string.up_available, s.release.name)
    is UpdateState.Downloading -> stringResource(R.string.up_loading, (s.progress * 100).toInt())
    is UpdateState.Ready -> stringResource(R.string.up_ready, s.release.name)
    is UpdateState.Installing -> stringResource(R.string.up_installing)
    is UpdateState.Failed -> stringResource(
        when (s.reason) { UpdateState.Reason.NETWORK -> R.string.up_fail_network; UpdateState.Reason.DAMAGED -> R.string.up_fail_damaged; UpdateState.Reason.INSTALL -> R.string.up_fail_install }
    )
}

private fun shows(s: UpdateState) = s is UpdateState.Available || s is UpdateState.Ready || s is UpdateState.Downloading || s is UpdateState.Installing

/** Appears only when the user can do something about a new version. */
@Composable
fun UpdateBanner() {
    val app = LocalApp.current
    val context = LocalContext.current
    val l = look
    val s by app.updater.state.collectAsStateWithLifecycle()
    var asked by rememberSaveable { mutableStateOf(false) }
    if (!shows(s)) return
    Slip {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Pic(R.drawable.ic_download, 26.dp, l.anorText)
                Column(Modifier.weight(1f)) {
                    Text(updateText(s) ?: "", color = l.ink, style = Words.name)
                    if (asked && !app.updater.canInstall()) Text(stringResource(R.string.up_permission), color = l.inkSoft, style = Words.small)
                }
            }
            (s as? UpdateState.Downloading)?.let { Meter(it.progress, height = 10.dp) }
            if (s is UpdateState.Available || s is UpdateState.Ready) BigButton(stringResource(R.string.up_do), {
                if (app.updater.canInstall()) app.updater.update() else {
                    asked = true
                    context.startActivity(app.updater.permissionSettings())
                }
            }, Modifier.fillMaxWidth())
        }
    }
}
