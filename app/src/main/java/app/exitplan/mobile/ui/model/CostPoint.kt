package app.exitplan.mobile.ui.model

data class CostPoint(val ts: Long, val costPct: Double)

fun List<CostPoint>.inWindow(minutes: Int, now: Long): List<CostPoint> =
    filter { it.ts > now - minutes * 60_000L && it.ts <= now && it.costPct.isFinite() }
        .sortedBy { it.ts }
