package com.ggervzsss.gasta.app.analytics

import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate

internal data class ReportWindow(
    val unit: ReportUnit, val date: LocalDate, val today: LocalDate,
) {
    val period = unit.period(date, today)
    val previous = unit.previous(date, today)
}

internal data class LoadedReport(
    val window: ReportWindow, val report: Report, val previous: Report?, val people: List<PeopleEvent>?,
)

internal suspend fun GastaModel.loadReport(
    home: Dashboard, target: ReportWindow, current: LoadedReport?, needsComparison: Boolean, needsPeople: Boolean,
): LoadedReport {
    // People shares the current scan with the glossary. A tab switch
    // within the same period only needs the missing people events.
    val cache = current?.takeIf { it.window == target }
    val known = cache?.report ?: reports.cached(home, target.period)
    val combined = if (needsPeople && known == null) store.reportWithPeople(target.period) else null
    val report = known ?: combined?.first ?: reports.read(home, target.period)
    val previous = cache?.previous ?: reports.cached(home, target.previous)
        ?: if (needsComparison) reports.read(home, target.previous) else null
    val people = cache?.people ?: combined?.second ?: if (needsPeople) store.people(target.period) else null
    return LoadedReport(target, report, previous, people)
}
