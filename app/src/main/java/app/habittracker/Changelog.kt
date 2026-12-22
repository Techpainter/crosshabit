package app.habittracker

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 5.11 (Techpainter, 21 dec, gelijk aan web): wat er nieuw is, te zien met een tik op "CrossHabit 5.11" onderaan Instellingen.
 * Per versie een paar korte regels, in de vijf talen van de app. Nieuwste bovenaan.
 */
class ChangeEntry(val version: String, val items: Map<String, List<String>>)

val CHANGELOG = listOf(
    ChangeEntry("5.13", mapOf(
        "nl" to listOf("Achtergrondfoto's van bekende personen, die elke 10 minuten wisselen.", "Afspraken uit een lokaal .ics-bestand, bijvoorbeeld uit Fossify Agenda.", "Avatar of emoji kiezen met een tik op de avatar; ook bij bekende personen.", "Rustiger kaarten: kleinere tekst, compacter, subtieler verloop en een klein schaduwrandje.", "Instellingen overzichtelijker, met een eigen groep Agenda en een voorbeeld bij Transparantie."),
        "en" to listOf("Background photos of famous people that change every 10 minutes.", "Appointments from a local .ics file, for example from Fossify Calendar.", "Choose an avatar or emoji with a tap on the avatar; famous people too.", "Calmer cards: smaller text, more compact, a subtler gradient and a small shadow edge.", "Clearer settings, with a Calendar group of its own and a preview for Transparency."),
        "de" to listOf("Hintergrundfotos bekannter Personen, die alle 10 Minuten wechseln.", "Termine aus einer lokalen .ics-Datei, zum Beispiel aus Fossify Kalender.", "Avatar oder Emoji mit einem Tipp auf den Avatar wählen; auch bei bekannten Personen.", "Ruhigere Karten: kleinere Schrift, kompakter, ein dezenterer Verlauf und ein kleiner Schattenrand.", "Übersichtlichere Einstellungen, mit einer eigenen Gruppe Kalender und einer Vorschau bei Transparenz."),
        "fr" to listOf("Photos de fond de personnes célèbres, qui changent toutes les 10 minutes.", "Rendez-vous depuis un fichier .ics local, par exemple de Fossify Agenda.", "Choisir un avatar ou un emoji en touchant l’avatar, aussi pour les personnes célèbres.", "Cartes plus calmes : texte plus petit, plus compactes, dégradé plus discret et petite ombre.", "Réglages plus clairs, avec un groupe Agenda à part et un aperçu pour la transparence."),
        "es" to listOf("Fotos de fondo de personas famosas que cambian cada 10 minutos.", "Citas de un archivo .ics local, por ejemplo de Fossify Calendar.", "Elige un avatar o un emoji tocando el avatar, también en personas famosas.", "Tarjetas más tranquilas: texto más pequeño, más compactas, un degradado más suave y una pequeña sombra.", "Ajustes más claros, con un grupo Calendario propio y una vista previa para la transparencia."),
    )),
    ChangeEntry("5.12", mapOf(
        "nl" to listOf("Afspraken uit je agenda-apps staan in Dag, tussen je habits.", "Habits: één veld om te zoeken en toe te voegen; mappen pauzeren.", "Nieuwe habitkaart met dagknoppen, Once en een schakelaar.", "Instellingen als groepen die je openklapt.", "Een nu-lijn in Gepland en een deadline bij to-do's."),
        "en" to listOf("Appointments from your calendar apps show in Day, between your habits.", "Habits: one field to search and add; pause folders.", "New habit card with day buttons, Once and a switch.", "Settings as groups you fold open.", "A now line in Scheduled and a deadline for to-dos."),
        "de" to listOf("Termine aus deinen Kalender-Apps stehen in Tag, zwischen deinen Habits.", "Habits: ein Feld zum Suchen und Hinzufügen; Ordner pausieren.", "Neue Habit-Karte mit Tagesknöpfen, Einmal und einem Schalter.", "Einstellungen als Gruppen zum Aufklappen.", "Eine Jetzt-Linie in Geplant und eine Frist für To-dos."),
        "fr" to listOf("Les rendez-vous de tes applis d’agenda apparaissent dans Jour, entre tes habitudes.", "Habitudes : un seul champ pour chercher et ajouter ; mettre des dossiers en pause.", "Nouvelle carte d’habitude avec boutons de jours, Une fois et un interrupteur.", "Réglages en groupes à déplier.", "Une ligne « maintenant » dans Planifié et une échéance pour les tâches."),
        "es" to listOf("Las citas de tus apps de calendario aparecen en Día, entre tus hábitos.", "Hábitos: un solo campo para buscar y añadir; pausar carpetas.", "Nueva tarjeta de hábito con botones de días, Una vez y un interruptor.", "Ajustes en grupos que se despliegan.", "Una línea de ahora en Programado y una fecha límite para tareas."),
    )),
    ChangeEntry("5.11", mapOf(
        "nl" to listOf("Rustiger kleuren: salie voor tabbladen en schakelaars.", "Kaarten met een zacht verloop, een licht randje bovenin en een korte schaduw.", "Frissere mapkleuren; donkere modus in grijsblauw.", "Importeren is ongedaan te maken.", "Avatars voor alle 502 rolmodellen.", "Opslaan gebeurt op de achtergrond.", "Gegevens uit de webversie blijven bewaard bij export en import."),
        "en" to listOf("Calmer colours: sage for tabs and switches.", "Cards with a soft gradient, a light top edge and a short shadow.", "Fresher folder colours; dark mode in grey blue.", "Importing can be undone.", "Avatars for all 502 role models.", "Saving happens in the background.", "Data from the web version is kept on export and import."),
        "de" to listOf("Ruhigere Farben: Salbei für Tabs und Schalter.", "Karten mit sanftem Verlauf, hellem Rand oben und kurzem Schatten.", "Frischere Ordnerfarben; dunkler Modus in Graublau.", "Importieren lässt sich rückgängig machen.", "Avatare für alle 502 Vorbilder.", "Speichern geschieht im Hintergrund.", "Daten aus der Webversion bleiben beim Export und Import erhalten."),
        "fr" to listOf("Couleurs plus calmes : sauge pour les onglets et les interrupteurs.", "Cartes avec un dégradé doux, un bord clair en haut et une ombre courte.", "Couleurs de dossiers plus fraîches ; mode sombre gris bleu.", "L’importation peut être annulée.", "Avatars pour les 502 modèles.", "L’enregistrement se fait en arrière-plan.", "Les données de la version web sont conservées à l’export et à l’import."),
        "es" to listOf("Colores más tranquilos: salvia para pestañas e interruptores.", "Tarjetas con un degradado suave, un borde claro arriba y una sombra corta.", "Colores de carpeta más frescos; modo oscuro en gris azulado.", "La importación se puede deshacer.", "Avatares para los 502 modelos.", "El guardado se hace en segundo plano.", "Los datos de la versión web se conservan al exportar e importar."),
    )),
    ChangeEntry("5.10", mapOf(
        "nl" to listOf("Leef vandaag als een persoon, met tijdelijke vinkjes.", "Personen zoeken in een lijst van 500 rolmodellen.", "Voortgang met mapkleuren en statussen per dag.", "Meerdere regels tegelijk plakken."),
        "en" to listOf("Live today as a person, with temporary ticks.", "Search people in a list of 500 role models.", "Progress with folder colours and a status per day.", "Paste several lines at once."),
        "de" to listOf("Heute leben wie eine Person, mit vorläufigen Haken.", "Personen in einer Liste von 500 Vorbildern suchen.", "Fortschritt mit Ordnerfarben und einem Status pro Tag.", "Mehrere Zeilen auf einmal einfügen."),
        "fr" to listOf("Vivre aujourd’hui comme une personne, avec des coches temporaires.", "Chercher des personnes parmi 500 modèles.", "Progression avec couleurs de dossiers et un statut par jour.", "Coller plusieurs lignes à la fois."),
        "es" to listOf("Vivir hoy como una persona, con marcas temporales.", "Buscar personas en una lista de 500 modelos.", "Progreso con colores de carpeta y un estado por día.", "Pegar varias líneas a la vez."),
    )),
)

fun changeItems(e: ChangeEntry, lang: String): List<String> = e.items[listOf("nl", "en", "de", "fr", "es").firstOrNull { lang.startsWith(it) } ?: "en"] ?: e.items["en"]!!

@Composable fun ChangelogSheet(onDismiss: () -> Unit) {
    val p = LocalPal.current; val lang = AppStore.db.lang
    BottomSheet("wat-is-nieuw", tr("changelog_title"), onDismiss) {
        SheetTitle(tr("changelog_title"))
        Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
            for (e in CHANGELOG) {
                Text("CrossHabit ${e.version}", color = p.muted, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                for (t in changeItems(e, lang)) Row(Modifier.padding(vertical = 3.dp)) {
                    Text("•", color = p.ink, fontSize = 14.sp, modifier = Modifier.padding(end = 8.dp))
                    Text(t, color = p.ink, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
        }
    }
}
