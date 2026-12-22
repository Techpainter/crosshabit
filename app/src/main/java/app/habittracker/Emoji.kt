package app.habittracker

import android.graphics.Paint
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.PaintCompat
import androidx.emoji2.emojipicker.EmojiPickerView

/*
 * Eén gedeelde emoji-kiezer (fase 4) voor personen en categorieën: de EmojiPickerView van Android in een bottom sheet.
 * Precies één emoji per icoon (vlag, huidskleur of familie telt als één), opgeslagen als tekst. Recent gebruikt staat bovenaan
 * (ingebouwd in de kiezer). Alleen kiezen door te tikken: geen zoekveld en geen toetsenbord.
 */

object Emoji {
    /** Precies één emoji (één grafeemcluster met een emojiteken erin), anders null. */
    fun single(text: String): String? {
        val s = text.trim(); if (s.isEmpty()) return null
        val it = android.icu.text.BreakIterator.getCharacterInstance(); it.setText(s)
        it.first(); val end = it.next()
        if (end != s.length) return null                              // meer dan één teken
        val isEmoji = s.codePoints().anyMatch { cp ->
            Character.getType(cp) == Character.OTHER_SYMBOL.toInt() || cp in 0x1F1E6..0x1F1FF || cp == 0x20E3 || cp in 0x1F300..0x1FAFF
        }
        return if (isEmoji) s else null
    }
    private val cache = HashMap<String, Boolean>()
    /** Kan dit toestel de emoji tonen? Zo niet: het standaardicoon. */
    fun show(e: String?, fallback: String): String {
        if (e.isNullOrEmpty()) return fallback
        if (Build.FINGERPRINT == "robolectric") return e
        val ok = cache.getOrPut(e) { try { PaintCompat.hasGlyph(Paint(), e) } catch (x: Exception) { true } }
        return if (ok) e else fallback
    }
}

/** Rond icoon (48dp) dat de emoji-kiezer opent. */
@Composable fun EmojiButton(emoji: String?, fallback: String, description: String, size: Int = 44, onPick: (String?) -> Unit, clearable: Boolean = false) {
    val p = LocalPal.current; var open by remember { mutableStateOf(false) }
    Box(Modifier.size(maxOf(size, 48).dp).clip(CircleShape).clickable(role = Role.Button) { open = true }.semantics { contentDescription = description },
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(size.dp).clip(CircleShape).background(p.bg).border(1.dp, p.line, CircleShape), contentAlignment = Alignment.Center) {
            if (emoji.isNullOrEmpty() && clearable) SmileyPlus(size.dp * 0.7f) else Text(Emoji.show(emoji, fallback), fontSize = (size * 0.55f).sp)
        }
    }
    if (open) EmojiSheet(clearable = clearable && !emoji.isNullOrEmpty(), onDismiss = { open = false }) { onPick(it); open = false }
}

/**
 * Schermvullend venster met de emoji-kiezer. Geen uitschuifblad: dat versleept zichzelf en dan scrolt de lijst niet.
 * Zo scrolt de kiezer zelf en is ook de onderste rij te zien en te kiezen.
 */
@Composable fun EmojiSheet(clearable: Boolean = false, onDismiss: () -> Unit, top: (@Composable () -> Unit)? = null, onPick: (String?) -> Unit) {
    val p = LocalPal.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(p.bg).systemBarsPadding().padding(horizontal = 12.dp).padding(top = 8.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("choose_an_icon"), color = p.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (clearable) Btn(tr("no_icon")) { onPick(null) }
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onDismiss)
                    .semantics { contentDescription = tr("close") }, contentAlignment = Alignment.Center) { Text("✕", color = p.ink, fontSize = 20.sp) }
            }
            top?.invoke()                                         // 5.13: bij een persoon met een avatar de keuze Avatar of Icoon
            // eigen thema (beige of donker), los van het systeemthema: koppen en categorie-iconen zwart of wit
            key(p.dark) { AndroidView(factory = { ctx -> EmojiPickerView(emojiContext(ctx, p.dark)).apply { emojiGridColumns = 8; setOnEmojiPickedListener { item -> Emoji.single(item.emoji)?.let { onPick(it) } } } },
                modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp)) }
        }
    }
}

/** Context met het thema van de app voor de emoji-kiezer (volgt Licht/Donker/Automatisch van de app, niet het systeem). */
fun emojiContext(ctx: android.content.Context, dark: Boolean): android.content.Context {
    val cfg = android.content.res.Configuration(ctx.resources.configuration)
    cfg.uiMode = (cfg.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or
        (if (dark) android.content.res.Configuration.UI_MODE_NIGHT_YES else android.content.res.Configuration.UI_MODE_NIGHT_NO)
    return android.view.ContextThemeWrapper(ctx, if (dark) R.style.EmojiPicker_Dark else R.style.EmojiPicker_Light).apply { applyOverrideConfiguration(cfg) }
}

/** Smiley met een klein plusje rechtsonder: "icoon toevoegen". Kleuren uit het thema. */
@Composable fun SmileyPlus(size: androidx.compose.ui.unit.Dp) {
    val p = LocalPal.current
    Box(Modifier.size(size)) {
        SvgPaths(FACE_HIGH, size, p.muted)
        Box(Modifier.align(Alignment.BottomEnd).size(size * 0.46f).clip(CircleShape).background(p.green), contentAlignment = Alignment.Center) {      // 5.5: groen plusje in de icoonkiezer
            Text("+", color = androidx.compose.ui.graphics.Color.White, fontSize = (size.value * 0.36f).sp, fontWeight = FontWeight.Bold, lineHeight = (size.value * 0.36f).sp)
        }
    }
}
