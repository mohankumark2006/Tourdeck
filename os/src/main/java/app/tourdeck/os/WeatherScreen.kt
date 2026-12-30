package app.tourdeck.os

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.tourdeck.os.design.*

/** Everything the service says that matters on a motorcycle: now on the left, the next two days on the right. */
@Composable
fun WeatherScreen(source: WeatherSource, modifier: Modifier, onAllow: () -> Unit) {
    when (val weather = source.now) {
        Weather.Loading -> DeckMessage("Loading weather", modifier.deckPanel(), loading = true)
        is Weather.Unavailable -> {
            val (help, act) = wayOut(weather.problem, source, onAllow)
            DeckMessage(
                weather.problem.title, modifier.deckPanel(), weather.problem.detail, R.drawable.os_ic_cloud, action = help, onAction = act
            )
        }
        is Weather.Report -> Row(modifier, Arrangement.spacedBy(DeckSpace.M.u)) {
            Now(weather, Modifier.weight(0.42f).fillMaxHeight())
            Later(weather, source, onAllow, Modifier.weight(0.58f).fillMaxHeight())
        }
    }
}

/** The button that can help. Without permission a new try would only fail again. */
private fun wayOut(problem: WeatherProblem?, source: WeatherSource, onAllow: () -> Unit): Pair<String, () -> Unit> =
    if (problem == WeatherProblem.NotAllowed) "Allow location" to onAllow else "Try again" to source::refresh

@Composable
private fun Now(report: Weather.Report, modifier: Modifier) = Column(
    modifier.deckPanel().verticalScroll(rememberScrollState()).padding(DeckSpace.CARD.u), Arrangement.spacedBy(DeckSpace.S.u)
) {
    val hour = report.now
    DeckText(report.place ?: "Near you", DeckType.Heading, lines = 2)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DeckSpace.L.u)) {
        SkyIcon(hour.sky, 120.u)
        Column {
            DeckText("${degrees(hour.celsius)}C", DeckType.Display)
            if (hour.words.isNotEmpty()) DeckText(hour.words, DeckType.Body, lines = 2)
        }
    }
    WeatherNote(report)
    // The amount and the chance are two different things, so each has its name.
    hour.rainMm?.let { DeckInfoRow(if (hour.hours == 1) "Rain this hour" else "Rain in ${hour.hours} hours", amountText(it)) }
    DeckInfoRow("Chance of rain", hour.rainChance?.let { "$it%" } ?: "Not supplied here")
    windText(hour)?.let { DeckInfoRow("Wind from", it) }
    hour.feels?.let { DeckInfoRow("Feels like", "${degrees(it)}C") }
    hour.humidity?.let { DeckInfoRow("Humidity", "$it%") }
}

@Composable
private fun Later(report: Weather.Report, source: WeatherSource, onAllow: () -> Unit, modifier: Modifier) = Column(
    modifier.deckPanel().padding(DeckSpace.CARD.u), Arrangement.SpaceBetween
) {
    val context = LocalContext.current
    val day = report.next.filter { it.at < report.now.at + 24 * WeatherHour.HOUR_MS } + report.now
    DeckText(
        "Next 24 hours: ${degrees(day.minOf { it.celsius })} to ${degrees(day.maxOf { it.celsius })}C", DeckType.Title, lines = 2
    )
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(DeckSpace.XL.u)) {
        report.next.forEach { Hour(it) }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DeckSpace.M.u)) {
        Column(Modifier.weight(1f)) {
            val time = clockTime(context, report.updatedAt)
            DeckText(
                if (report.live) "Live, updated $time" else "Cached, from $time" + report.problem?.let { ". " + it.title }.orEmpty(),
                DeckType.Label, color = if (report.live) Deck.Text else Deck.Warning, lines = 2
            )
            DeckText(
                "Forecast, not measured here. ${report.credit.name}, ${report.credit.licence}. Town © OpenStreetMap",
                DeckType.Small, color = Deck.TextSoft, lines = 3
            )
        }
        if (source.busy) DeckSpinner(DeckSize.ICON.u)
        else if (!report.live) {
            val (help, act) = wayOut(report.problem, source, onAllow)
            DeckButton(help, Modifier.heightIn(min = DeckSize.TOUCH_PAGE.dp), onTap = act)
        }
    }
}

/** One column: time, sky, temperature, rain, wind. */
@Composable
private fun Hour(hour: WeatherHour) {
    val context = LocalContext.current
    val time = clockTime(context, hour.at)
    val wind = hour.wind?.let { "${SpeedUnit.current.of(it)}" }
    val said = listOfNotNull(
        time, "${degrees(hour.celsius)}C", hour.words.ifEmpty { null }, hour.rainMm?.let(::amountText),
        hour.rainChance?.let { "$it percent chance of rain" }, windText(hour)?.let { "wind $it" }
    ).joinToString()
    Column(
        Modifier.clearAndSetSemantics { contentDescription = said },
        Arrangement.spacedBy(DeckSpace.S.u), Alignment.CenterHorizontally
    ) {
        DeckText(time, DeckType.Label)
        // Farther ahead the service knows only longer steps.
        DeckText(if (hour.hours == 1) "" else "${hour.hours} h", DeckType.Small, color = Deck.TextSoft)
        SkyIcon(hour.sky, 84.u)
        DeckText(degrees(hour.celsius), DeckType.Number)
        DeckText(hour.rainMm?.let(::amountText) ?: "–", DeckType.Label, color = if (hour.rains) Deck.Cyan else Deck.TextSoft)
        hour.rainChance?.let { DeckText("$it%", DeckType.Label, color = Deck.Cyan) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DeckSpace.XS.u)) {
            hour.from?.let { WindArrow(it) }
            DeckText(wind?.let { "$it ${SpeedUnit.current.label}" } ?: "–", DeckType.Label, color = Deck.Text)
        }
    }
}

/** Points where the wind blows to, with north on top. */
@Composable
private fun WindArrow(from: Int) = Canvas(Modifier.size(24.u)) {
    rotate(from + 180f) {
        drawPath(Path().apply {
            moveTo(size.width / 2, 0f)
            lineTo(size.width * 0.85f, size.height)
            lineTo(size.width / 2, size.height * 0.75f)
            lineTo(size.width * 0.15f, size.height)
            close()
        }, Deck.Cyan)
    }
}
