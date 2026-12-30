package app.tourdeck.os

/** A forecast as every service gives it, whatever its own format. */
data class Forecast(val hours: List<WeatherHour>)

/** One weather service. The repository, the cache and the screens never see more of it than this. */
interface WeatherProvider {
    val credit: WeatherCredit

    /**
     * The weather at [at], which is already rounded. [since] is the [Answer.New.stamp] of the answer we have; then
     * [Answer.Same] may come back. Every failure is a [WeatherException].
     */
    suspend fun ask(at: Point, since: String?): Answer

    sealed interface Answer {
        /** Before this time the service would only repeat itself. */
        val goodUntil: Long?

        class New(val forecast: Forecast, val stamp: String?, override val goodUntil: Long?) : Answer
        class Same(override val goodUntil: Long?) : Answer
    }
}

/** [pauseMs] is how long the service wants to be left alone. */
class WeatherException(val problem: WeatherProblem, val pauseMs: Long = 0, cause: Throwable? = null) :
    Exception(problem.title, cause)
