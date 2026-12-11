package app.habittracker

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/*
 * 5.9 (4.1, 4.2; gelijk aan web MARK in icons.ts): één maat voor de plus en het vinkje in de groene plusknop van Habits en in het
 * bibliotheek-icoon bij personen. Even groot, even dik en altijd in het midden van hun cirkel. Pas alleen hier de maat aan.
 */
object Mark {
    val SIZE = 10.dp
    val STROKE = 2.5.dp
    /** Vinkje als fracties van [SIZE] rond het midden. */
    val CHECK = listOf(-0.5f to 0.02f, -0.16f to 0.38f, 0.5f to -0.38f)
}

/** Plus rond [c]; [scale] voor een pop-animatie. */
fun DrawScope.drawMarkPlus(c: Offset, color: Color, scale: Float = 1f) {
    val a = Mark.SIZE.toPx() * scale / 2; val w = Mark.STROKE.toPx()
    drawLine(color, Offset(c.x - a, c.y), Offset(c.x + a, c.y), w, StrokeCap.Round)
    drawLine(color, Offset(c.x, c.y - a), Offset(c.x, c.y + a), w, StrokeCap.Round)
}

/** Vinkje rond [c], getekend tot [progress] (0…1) van zijn lengte. */
fun DrawScope.drawMarkCheck(c: Offset, color: Color, progress: Float = 1f, scale: Float = 1f) {
    if (progress <= 0f) return
    val s = Mark.SIZE.toPx() * scale
    val pts = Mark.CHECK.map { (x, y) -> Offset(c.x + x * s, c.y + y * s) }
    val path = Path().apply { moveTo(pts[0].x, pts[0].y); lineTo(pts[1].x, pts[1].y); lineTo(pts[2].x, pts[2].y) }
    val part = if (progress >= 1f) path else Path().also { val m = PathMeasure(); m.setPath(path, false); m.getSegment(0f, m.length * progress, it, true) }
    drawPath(part, color, style = Stroke(Mark.STROKE.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}
