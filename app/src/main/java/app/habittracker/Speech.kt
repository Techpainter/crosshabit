package app.habittracker

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/*
 * Spraakherkenning (4.0): één centrale plek voor alle tekstvelden.
 * Gebruikt de ingebouwde spraakherkenning van Android (RecognizerIntent): geen eigen spraakscherm, geen eigen opname,
 * dus ook geen microfoontoestemming voor deze app (die regelt de spraakapp zelf).
 * De herkende tekst komt in het veld en wordt nooit automatisch opgeslagen. Typen blijft altijd mogelijk.
 *
 * Gebruik in een nieuw veld (één regel):
 *     OutlinedTextField(tekst, { tekst = it.take(MAX) }, …, trailingIcon = { SpeechMic(tekst, MAX, "Naam") { tekst = it } })
 */

/** Microfoonicoon (24-raster): capsule, boog en voetje. */
val MIC = listOf("M12 3.5a2.75 2.75 0 0 0-2.75 2.75v5.5a2.75 2.75 0 0 0 5.5 0v-5.5A2.75 2.75 0 0 0 12 3.5z", "M6 11.5a6 6 0 0 0 12 0", "M12 17.5V20.5M9 20.5h6")

object Speech {
    /** Uitkomst van één keer inspreken. */
    sealed class Outcome {
        class Heard(val text: String) : Outcome()
        object Cancelled : Outcome()           // zelf geannuleerd of teruggegaan: geen melding
        object NoMatch : Outcome()             // niets verstaan
        object Audio : Outcome()               // microfoon niet beschikbaar (vaak: de spraakapp mag de microfoon niet gebruiken)
        object Network : Outcome()             // online herkenning zonder verbinding
        object Failed : Outcome()              // overige fouten van de spraakapp
    }

    /** Spraakopdracht in de taal van de app (Nederlands of Engels). */
    fun intent(lang: String, prompt: String): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag(lang)).putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, tag(lang))
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1).putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
    fun tag(lang: String) = if (lang == "en") "en-GB" else "nl-NL"

    /** Resultaat van de spraakapp vertalen naar een uitkomst. */
    fun outcome(resultCode: Int, data: Intent?): Outcome = when (resultCode) {
        Activity.RESULT_OK -> data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull { it.isNotBlank() }?.let { Outcome.Heard(it.trim()) } ?: Outcome.NoMatch
        Activity.RESULT_CANCELED -> Outcome.Cancelled
        RecognizerIntent.RESULT_NO_MATCH -> Outcome.NoMatch
        RecognizerIntent.RESULT_AUDIO_ERROR -> Outcome.Audio
        RecognizerIntent.RESULT_NETWORK_ERROR -> Outcome.Network
        else -> Outcome.Failed
    }

    /**
     * Vaste regel voor bestaande tekst: de herkende tekst komt er met een spatie achter (toevoegen, nooit vervangen).
     * Een leeg veld begint met een hoofdletter. Een punt aan het eind van het ingesproken stuk valt weg. Nooit langer dan [max] tekens.
     */
    fun append(old: String, heard: String, max: Int): String {
        // spraakherkenning zet vaak zelf een punt achter de zin: die halen we weg
        val h = heard.trim().replace(Regex("\\s+"), " ").trimEnd('.', ' '); if (h.isEmpty()) return old
        val base = old.trimEnd()
        return (if (base.isEmpty()) h.replaceFirstChar { it.uppercaseChar() } else "$base $h").take(max)
    }

    /**
     * Opnieuw op de microfoon: staat het vorige ingesproken resultaat nog ongewijzigd in het veld, dan verdwijnt het
     * (terug naar de tekst van daarvoor). Heb je het intussen zelf aangepast, dan blijft het veld zoals het is.
     */
    fun beforeRedictate(value: String, base: String?, produced: String?): String =
        if (produced != null && value == produced) base ?: "" else value

    /** Korte uitleg bij een fout (null = niets melden). */
    fun message(o: Outcome, lang: String): String? {
        fun l(nl: String, en: String) = if (lang == "en") en else nl
        return when (o) {
            is Outcome.Heard, Outcome.Cancelled -> null
            Outcome.NoMatch -> l("Geen tekst herkend. Probeer het nog eens of typ de tekst.", "No text recognised. Try again or type the text.")
            Outcome.Audio -> l("De microfoon is niet beschikbaar. Geef de spraakapp toegang tot de microfoon in de Android-instellingen.", "The microphone is not available. Allow the speech app to use the microphone in Android settings.")
            Outcome.Network -> l("Spraakherkenning kon geen verbinding maken. Probeer het later opnieuw of typ de tekst.", "Speech recognition could not connect. Try again later or type the text.")
            Outcome.Failed -> l("Spraakherkenning lukte niet. Probeer het opnieuw of typ de tekst.", "Speech recognition did not work. Try again or type the text.")
        }
    }
    fun unavailable(lang: String) = if (lang == "en") "Speech recognition is not available on this device. You can still type the text."
        else "Spraakherkenning is niet beschikbaar op dit toestel. Je kunt de tekst gewoon typen."

    /** Melding die ook boven een venster (bijv. Habit bewerken) zichtbaar is. */
    fun tell(ctx: Context, text: String) = Toast.makeText(ctx, text, Toast.LENGTH_LONG).show()
}

/**
 * Microfoonknop voor rechts in een tekstveld (48dp, overal hetzelfde). [label] = naam van het veld (voor de schermlezer).
 * De herkende tekst wordt achter [value] gezet (zie [Speech.append]) en via [onValue] teruggegeven; het veld blijft bewerkbaar.
 */
@Composable fun SpeechMic(value: String, max: Int, label: String, onValue: (String) -> Unit) {
    val ctx = LocalContext.current; val p = LocalPal.current; val lang = AppStore.db.lang
    // Opnieuw inspreken vervangt het vorige ingesproken resultaat (4.8); wat je zelf had getypt blijft staan.
    var base by remember { mutableStateOf<String?>(null) }          // tekst vóór het inspreken
    var produced by remember { mutableStateOf<String?>(null) }      // wat het vorige inspreken opleverde
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        when (val o = Speech.outcome(r.resultCode, r.data)) {
            is Speech.Outcome.Heard -> { val v = Speech.append(base ?: value, o.text, max); produced = v; onValue(v) }
            else -> Speech.message(o, lang)?.let { Speech.tell(ctx, it) }
        }
    }
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) {
            val b = Speech.beforeRedictate(value, base, produced); if (b != value) onValue(b); base = b; produced = null
            try { launcher.launch(Speech.intent(lang, label)) }
            catch (e: ActivityNotFoundException) { Speech.tell(ctx, Speech.unavailable(lang)) }      // geen spraakapp op het toestel
            catch (e: SecurityException) { Speech.tell(ctx, Speech.unavailable(lang)) }
        }.semantics { contentDescription = t("Inspreken: $label", "Dictate: $label") }, contentAlignment = Alignment.Center) {
        SvgPaths(MIC, 22.dp, p.muted)
    }
}
