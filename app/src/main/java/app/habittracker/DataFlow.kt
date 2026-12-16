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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.semantics.contentDescription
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
    /** 5.11 (audit A-07): grotere bestanden worden niet gelezen (een volledige back-up is ruim kleiner). */
    const val MAX_IMPORT_BYTES = 20 * 1024 * 1024
    /**
     * 5.11 (audit A-04): schrijft [text] met afkappen ("wt"), zodat een groter bestand dat overschreven wordt geen oude bytes houdt,
     * en leest het daarna terug. false als het bestand niet precies [text] bevat (dan geldt de export als mislukt).
     */
    fun writeVerified(open: (String) -> java.io.OutputStream?, read: () -> java.io.InputStream?, text: String): Boolean {
        val bytes = text.toByteArray()
        (open("wt") ?: return false).use { it.write(bytes) }
        val back = read()?.use { readLimited(it, bytes.size + 1) } ?: return false
        return back == text
    }
    /** Leest hoogstens [max] bytes als tekst; null als het bestand groter is. */
    fun readLimited(input: java.io.InputStream, max: Int = MAX_IMPORT_BYTES): String? {
        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(64 * 1024); var total = 0
        while (true) {
            val n = input.read(buf); if (n < 0) break
            total += n; if (total > max) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray().decodeToString()
    }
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
            if (!DataFlow.writeVerified({ ctx.contentResolver.openOutputStream(uri, it) }, { ctx.contentResolver.openInputStream(uri) }, text)) error("niet goed opgeslagen")
            AppStore.dbRaw.markExported(System.currentTimeMillis()); Ui.commit(ctx); Ui.say(tr("export_saved") + " " + tr("export_backup_reminder"), 7000L)
        } catch (e: Exception) { Ui.fb = tr("saving_failed") }
    }
    var rescueOut by remember { mutableStateOf(false) }
    val rescuer = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val r = AppStore.rescue; rescueOut = false
        if (uri == null || r == null) return@rememberLauncherForActivityResult
        Ui.fb = try { if (!DataFlow.writeVerified({ ctx.contentResolver.openOutputStream(uri, it) }, { ctx.contentResolver.openInputStream(uri) }, r.raw)) error("niet goed opgeslagen"); tr("export_saved") }
                catch (e: Exception) { tr("saving_failed") }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = try { ctx.contentResolver.openInputStream(uri)?.use { DataFlow.readLimited(it) } } catch (e: Exception) { null }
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
 * 5.9 (exportblad, gelijk aan web exportState): of "Exporteren" actief is en welke ene foutmelding de foutregel toont.
 * Te kort (na NFC) zodra er iets in het eerste veld staat; ongelijk zodra het tweede veld niet leeg is.
 */
fun exportState(pw: String, pw2: String): Pair<Boolean, String?> {
    val ok = ExportCrypto.passwordOk(pw)
    val err = when { pw.isNotEmpty() && !ok -> "pw_too_short"; pw2.isNotEmpty() && pw != pw2 -> "pw_mismatch"; else -> null }
    return (ok && pw == pw2) to err
}

/** Veld met vast label erboven (niet zwevend), 54 dp hoog, oog-knop rechts in het veld. */
@Composable private fun PwField(value: String, onValue: (String) -> Unit, label: String, show: Boolean, onShow: () -> Unit, tag: String, modifier: Modifier = Modifier,
                                ime: ImeAction = ImeAction.Done, onIme: () -> Unit = {}) {
    val p = LocalPal.current
    Text(label, color = p.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
    OutlinedTextField(value, { onValue(it.take(200)) }, modifier.fillMaxWidth().heightIn(min = 54.dp).testTag(tag), singleLine = true,
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ime, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions { onIme() },
        trailingIcon = {
            Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(role = Role.Button, onClick = onShow)
                .semantics { contentDescription = tr(if (show) "hide_password" else "show_password") }, contentAlignment = Alignment.Center) {
                SvgPaths(if (show) EYE_OFF else EYE, 22.dp, p.muted)
            }
        },
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.acc, unfocusedBorderColor = p.line, focusedTextColor = p.ink, unfocusedTextColor = p.ink, cursorColor = p.ink))
    Spacer(Modifier.height(10.dp))
}

/** Foutregel met vaste hoogte, altijd aanwezig (leeg = onzichtbaar): het blad verspringt nooit. */
@Composable private fun ErrorRow(text: String?, tag: String) =
    Text(text ?: "", color = LocalPal.current.remove, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2,
        modifier = Modifier.fillMaxWidth().height(20.dp).testTag(tag).semantics { liveRegion = LiveRegionMode.Assertive })

/** Primaire knop met spinner tijdens het werk; zelfde hoogte. */
@Composable private fun BusyBtn(text: String, busyText: String, busy: Boolean, enabled: Boolean, tag: String, onClick: () -> Unit) {
    val p = LocalPal.current; val on = enabled || busy
    val bg = if (on) p.accBtn else p.disabledBg; val fg = if (on) p.onBtn else p.disabledFg
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).background(bg)
        .clickable(enabled = enabled && !busy, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp).testTag(tag)
        .semantics { if (busy) liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (busy) { CircularProgressIndicator(Modifier.size(16.dp), color = fg, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
        Text(if (busy) busyText else text, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * 5.9 (exportblad): "Export beveiligen" als onderblad boven het toetsenbord. Vaste volgorde zonder voorwaardelijke rijen: titel, uitleg,
 * twee velden, foutregel, Exporteren, Annuleren, link "Zonder wachtwoord". Tijdens versleutelen alleen andere knoptekst met spinner.
 */
@Composable private fun ExportDialog(onClose: () -> Unit, deliver: (String) -> Unit) {
    val p = LocalPal.current; val scope = rememberCoroutineScope()
    var pw by remember { mutableStateOf("") }; var pw2 by remember { mutableStateOf("") }; var show by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }; var plainAsk by remember { mutableStateOf(false) }
    val second = remember { FocusRequester() }
    val (canSubmit, err) = exportState(pw, pw2)
    val close = { if (!busy) onClose() }
    val go = {
        if (canSubmit && !busy) {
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
    BottomSheet("export-wachtwoord", tr("export_pw_title"), close, locked = busy) {
        SheetTitle(tr("export_pw_title"), size = 24)
        Muted(tr("export_pw_hint"), 15.sp, Modifier.padding(bottom = 14.dp))
        PwField(pw, { pw = it }, tr("password"), show, { show = !show }, "export-pw", ime = ImeAction.Next, onIme = { second.requestFocus() })
        PwField(pw2, { pw2 = it }, tr("password_repeat"), show, { show = !show }, "export-pw2", Modifier.focusRequester(second), onIme = go)
        ErrorRow(err?.let { tr(it) }, "export-fout")
        SheetGap(10.dp)
        BusyBtn(tr("export"), tr("encrypting"), busy, canSubmit, "export-ja", go)
        SheetGap(8.dp)
        WideBtn(tr("cancel"), enabled = !busy) { close() }
        Text(tr("export_without_password"), color = p.muted, fontSize = 14.sp, textDecoration = TextDecoration.Underline,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp).heightIn(min = 44.dp).wrapContentHeight()
                .clickable(enabled = !busy, role = Role.Button) { plainAsk = true }.padding(horizontal = 12.dp).testTag("export-zonder"))
    }
}

/** 5.9: wachtwoord bij importeren, in hetzelfde onderblad (vast label, oog-knop, foutregel met vaste hoogte, spinner in de knop). */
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
    BottomSheet("import-wachtwoord", tr("import_pw_title"), close, locked = busy) {
        SheetTitle(tr("import_pw_title"), size = 24)
        Muted(tr("import_pw_intro"), 15.sp, Modifier.padding(bottom = 14.dp))
        PwField(pw, { pw = it; err = null }, tr("password"), show, { show = !show }, "import-pw", onIme = go)
        ErrorRow(err, "import-fout")
        SheetGap(10.dp)
        BusyBtn(tr("unlock"), tr("decrypting"), busy, pw.isNotEmpty(), "import-openen", go)
        SheetGap(8.dp)
        WideBtn(tr("cancel"), enabled = !busy) { close() }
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
            AppStore.importDb(d); Ui.filters.keys.toList().forEach { Ui.filters[it] = ALL }
            Ui.commit(ctx)
            Ui.scope?.launch { if (Ui.toast(tr("imported"), tr("undo"), ImportFlow.UNDO_MS) && AppStore.undoImport()) { Ui.filters.keys.toList().forEach { Ui.filters[it] = ALL }; Ui.commit(ctx) } }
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

