package app.habittracker

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * 5.8 (audit AUD-005, specificatie 3a): exporteren standaard met wachtwoord, onversleuteld alleen na een bewuste keuze met
 * waarschuwing. Importeren herkent een versleutelde export en vraagt dan het wachtwoord; pas na geslaagde ontsleuteling en
 * controle van de inhoud wordt er iets vervangen. Versleutelen en ontsleutelen gebeuren buiten de hoofdthread.
 * Het wachtwoord staat alleen in de staat van het venster (nooit in opslag of logboek).
 * Ook: de melding bij onleesbare opslag (AUD-003) en de melding als opslaan mislukt (AUD-006).
 */
object DataFlow {
    /** Exportvenster open? */
    var exporting by mutableStateOf(false)
    /** Gekozen importbestand: tekst en of het versleuteld is. */
    var importing by mutableStateOf<Pair<String, Boolean>?>(null)
    internal var startImport: () -> Unit = {}
    fun startExport() { exporting = true }
    fun startImport() = startImport.invoke()
    fun fileName() = "crosshabit-" + LocalDate.now() + ".json"
}

/** Alles wat bij exporteren, importeren en opslagproblemen hoort; één keer in de app. */
@Composable fun DataHost() {
    val ctx = LocalContext.current
    var outText by remember { mutableStateOf<String?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val text = outText; outText = null
        if (uri == null || text == null) return@rememberLauncherForActivityResult
        try {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } ?: error("geen stroom")
            AppStore.dbRaw.markExported(System.currentTimeMillis()); Ui.commit(ctx); Ui.fb = tr("export_saved")
        } catch (e: Exception) { Ui.fb = tr("saving_failed") }
    }
    var rescueOut by remember { mutableStateOf(false) }
    val rescuer = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val r = AppStore.rescue; rescueOut = false
        if (uri == null || r == null) return@rememberLauncherForActivityResult
        Ui.fb = try { ctx.contentResolver.openOutputStream(uri)?.use { it.write(r.raw.toByteArray()) } ?: error("geen stroom"); tr("export_saved") }
                catch (e: Exception) { tr("saving_failed") }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = try { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } } catch (e: Exception) { null }
        DataFlow.importing = when {
            text == null -> { Ui.fb = tr("this_file_can_t_be_imported"); null }
            ExportCrypto.isEnvelope(text) -> text to true
            Json.parseImport(text) == null -> { Ui.fb = tr("this_file_can_t_be_imported"); null }
            else -> text to false
        }
    }
    DisposableEffect(Unit) {
        DataFlow.startImport = { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        AppStore.onSaveFailed = {
            Ui.scope?.launch { if (Ui.toast(tr("save_failed_export"), tr("export"), 12_000)) DataFlow.startExport() }
        }
        onDispose { AppStore.onSaveFailed = null }
    }
    val deliver: (String) -> Unit = { text -> outText = text; exporter.launch(DataFlow.fileName()) }
    if (DataFlow.exporting) ExportDialog(onClose = { DataFlow.exporting = false }, deliver = deliver)
    DataFlow.importing?.let { (text, enc) ->
        if (enc) ImportPasswordDialog(text, onClose = { DataFlow.importing = null }, onPlain = { DataFlow.importing = it to false })
        else ImportConfirm(text) { DataFlow.importing = null }
    }
    val r = AppStore.rescue
    if (r != null && !DataFlow.exporting && !rescueOut) RescueDialog(r) {
        rescueOut = true; rescuer.launch("crosshabit-reservekopie-" + LocalDate.now() + ".json")
    }
}

/**
 * Venster met invoervelden (zelfde vorm als de andere vensters): titel, inhoud, knoppen rechts onderaan.
 * Als laag in het app-venster (geen apart systeemvenster), net als Habit bewerken: zo blijft het boven het toetsenbord
 * (imePadding) en sluit terug of tikken naast het venster het, behalve tijdens versleutelen of ontsleutelen.
 */
@Composable private fun FieldDialog(tag: String, title: String, onDismiss: () -> Unit, buttons: @Composable RowScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current; val dismiss by rememberUpdatedState(onDismiss)
    androidx.activity.compose.BackHandler { dismiss() }
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = .32f))
        .pointerInput(Unit) { detectTapGestures { dismiss() } }         // tikken naast het venster = sluiten (terug kan ook)
        .windowInsetsPadding(WindowInsets.safeDrawing).imePadding().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(p.surface)
            .pointerInput(Unit) { detectTapGestures { } }          // tikken op het venster zelf sluit het niet (zonder klik-semantiek)
            .semantics { paneTitle = title }
            .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp).testTag(tag)) {
            Text(title, color = p.ink, fontSize = 22.sp, modifier = Modifier.padding(bottom = 16.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically, content = buttons)
        }
    }
}

@Composable private fun pwColors() = LocalPal.current.let { p ->
    OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line, focusedTextColor = p.ink, unfocusedTextColor = p.ink,
        focusedLabelColor = p.acc, unfocusedLabelColor = p.muted, cursorColor = p.ink)
}

@Composable private fun PasswordField(value: String, onValue: (String) -> Unit, label: String, show: Boolean, tag: String, modifier: Modifier = Modifier,
                                      ime: ImeAction = ImeAction.Done, onIme: () -> Unit = {}) {
    OutlinedTextField(value, { onValue(it.take(200)) }, modifier.fillMaxWidth().testTag(tag), singleLine = true, label = { Text(label) },
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ime, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions { onIme() }, shape = RoundedCornerShape(10.dp), colors = pwColors())
}

@Composable private fun ShowPassword(show: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Checkbox) { onChange(!show) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(show, null, colors = CheckboxDefaults.colors(checkedColor = p.acc, uncheckedColor = p.muted, checkmarkColor = p.bg))
        Body(tr("show_password"), 14.sp, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable private fun Busy(text: String) {
    val p = LocalPal.current
    Row(Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(18.dp), color = p.acc, strokeWidth = 2.dp)
        Muted(text, 13.sp, Modifier.padding(start = 10.dp))
    }
}

@Composable private fun ErrorText(text: String, tag: String = "fout") =
    Text(text, color = LocalPal.current.remove, fontSize = 13.sp, modifier = Modifier.testTag(tag).semantics { liveRegion = LiveRegionMode.Assertive })

@Composable private fun ExportDialog(onClose: () -> Unit, deliver: (String) -> Unit) {
    val p = LocalPal.current; val scope = rememberCoroutineScope()
    var pw by remember { mutableStateOf("") }; var pw2 by remember { mutableStateOf("") }; var show by remember { mutableStateOf(false) }
    var tried by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; var plainAsk by remember { mutableStateOf(false) }
    val second = remember { FocusRequester() }
    val close = { if (!busy) onClose() }
    val go = {
        tried = true
        if (ExportCrypto.passwordOk(pw) && pw == pw2 && !busy) {
            busy = true
            val plain = Json.exportText(AppStore.dbRaw); val secret = pw
            scope.launch {
                val env = try { withContext(Dispatchers.Default) { ExportCrypto.encrypt(plain, secret) } } catch (e: Exception) { null }
                if (env == null) { busy = false; Ui.fb = tr("saving_failed") } else { onClose(); deliver(env) }
            }
        }
    }
    if (plainAsk) {
        AlertDialog(onDismissRequest = { plainAsk = false }, modifier = Modifier.testTag("export-onversleuteld"),
            title = { Row(verticalAlignment = Alignment.CenterVertically) { WarningSign(26.dp); Text(tr("export_plain_title"), Modifier.padding(start = 10.dp)) } },
            text = { Text(tr("export_plain_warning")) },
            confirmButton = { TextButton({ onClose(); deliver(Json.exportText(AppStore.dbRaw)) }, Modifier.testTag("export-onversleuteld-ja"),
                colors = ButtonDefaults.textButtonColors(contentColor = p.remove)) { Text(tr("export_plain_confirm"), fontWeight = FontWeight.SemiBold) } },
            dismissButton = { TextButton({ plainAsk = false }) { Text(tr("cancel")) } })
        return
    }
    val short = (tried || pw.isNotEmpty()) && !ExportCrypto.passwordOk(pw)
    val mismatch = (tried || pw2.isNotEmpty()) && pw != pw2
    val err = if (short && (tried || pw.isNotEmpty())) tr("pw_too_short") else if (mismatch) tr("pw_mismatch") else null
    FieldDialog("export-wachtwoord", tr("export_pw_title"), close, buttons = {
        TextButton(close, enabled = !busy) { Text(tr("cancel"), color = p.ink) }
        TextButton({ if (!busy) plainAsk = true }, Modifier.testTag("export-zonder"), enabled = !busy) { Text(tr("export_without_password"), color = p.ink) }
        TextButton(go, Modifier.testTag("export-ja"), enabled = !busy) { Text(tr("export"), color = p.ink, fontWeight = FontWeight.SemiBold) }
    }) {
        Body(tr("export_pw_intro"), 14.sp)
        PasswordField(pw, { pw = it }, tr("password"), show, "export-pw", ime = ImeAction.Next, onIme = { second.requestFocus() })
        PasswordField(pw2, { pw2 = it }, tr("password_repeat"), show, "export-pw2", Modifier.focusRequester(second), onIme = go)
        ShowPassword(show) { show = it }
        err?.let { ErrorText(it) }
        Muted(tr("pw_no_recovery"), 12.sp)
        if (busy) Busy(tr("encrypting"))
    }
}

@Composable private fun ImportPasswordDialog(text: String, onClose: () -> Unit, onPlain: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var pw by remember { mutableStateOf("") }; var show by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }; var err by remember { mutableStateOf<String?>(null) }
    val close = { if (!busy) onClose() }
    val go = {
        if (!busy && pw.isNotEmpty()) {
            busy = true; err = null; val secret = pw
            scope.launch {
                val res = withContext(Dispatchers.Default) {
                    try { val plain = ExportCrypto.decrypt(text, secret); if (Json.parseImport(plain) == null) Result.failure(ExportCrypto.Error("crypt_bad_file")) else Result.success(plain) }
                    catch (e: ExportCrypto.Error) { Result.failure(e) } catch (e: Exception) { Result.failure(ExportCrypto.Error("crypt_bad_file")) }
                }
                res.onSuccess { onPlain(it) }.onFailure { busy = false; err = tr((it as? ExportCrypto.Error)?.code ?: "crypt_bad_file") }
            }
        }
    }
    val p = LocalPal.current
    FieldDialog("import-wachtwoord", tr("import_pw_title"), close, buttons = {
        TextButton(close, enabled = !busy) { Text(tr("cancel"), color = p.ink) }
        TextButton(go, Modifier.testTag("import-openen"), enabled = !busy) { Text(tr("unlock"), color = p.ink, fontWeight = FontWeight.SemiBold) }
    }) {
        Body(tr("import_pw_intro"), 14.sp)
        PasswordField(pw, { pw = it; err = null }, tr("password"), show, "import-pw", onIme = go)
        ShowPassword(show) { show = it }
        err?.let { ErrorText(it, "import-fout") }
        if (busy) Busy(tr("decrypting"))
    }
}

@Composable private fun ImportConfirm(text: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val d = remember(text) { Json.parseImport(text) }
    if (d == null) { LaunchedEffect(Unit) { onClose() }; return }
    AlertDialog(onDismissRequest = onClose, modifier = Modifier.testTag("import-vraag"),
        text = { Text(trn("import_n_planned_habits", d.habits.count { it.active })) },
        confirmButton = { TextButton({
            onClose()
            AppStore.replaceDb(d); AppStore.rt.cursor = System.currentTimeMillis(); Ui.filters.keys.toList().forEach { Ui.filters[it] = ALL }
            Ui.commit(ctx); Ui.fb = tr("imported")
        }, Modifier.testTag("import-ja")) { Text(tr("import")) } },
        dismissButton = { TextButton(onClose) { Text(tr("cancel")) } })
}

@Composable private fun RescueDialog(r: AppStore.Rescue, onSave: () -> Unit) {
    val p = LocalPal.current
    AlertDialog(onDismissRequest = { AppStore.dismissRescue() }, modifier = Modifier.testTag("opslag-onleesbaar"),
        title = { Row(verticalAlignment = Alignment.CenterVertically) {
            WarningSign(26.dp); Text(tr(if (r.problem == "newer") "rescue_newer_title" else "rescue_corrupt_title"), Modifier.padding(start = 10.dp)) } },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr(if (r.problem == "newer") "rescue_newer" else "rescue_corrupt"))
            if (!r.kept) Text(tr("rescue_not_kept"), color = p.remove, fontWeight = FontWeight.SemiBold)
        } },
        confirmButton = { TextButton(onSave, Modifier.testTag("reservekopie-bewaren")) { Text(tr("rescue_save"), fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton({ AppStore.dismissRescue() }) { Text(tr("close")) } })
}

/** 5.8 (audit G5): rustige herinnering bovenin Dag als de laatste export langer dan 30 dagen geleden is. */
@Composable fun ExportReminder() {
    val ctx = LocalContext.current; val db = AppStore.db; val p = LocalPal.current
    if (!db.exportDue(System.currentTimeMillis())) return
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(12.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(12.dp)).padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 2.dp)
        .testTag("export-herinnering").semantics { liveRegion = LiveRegionMode.Polite }) {
        Body(tr("export_reminder"), 13.sp, modifier = Modifier.padding(end = 8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton({ AppStore.dbRaw.snoozeExport(System.currentTimeMillis()); Ui.commit(ctx) }, Modifier.testTag("export-later")) { Text(tr("later"), color = p.muted) }
            TextButton({ DataFlow.startExport() }, Modifier.testTag("export-nu")) { Text(tr("export"), color = p.ink, fontWeight = FontWeight.SemiBold) }
        }
    }
}

