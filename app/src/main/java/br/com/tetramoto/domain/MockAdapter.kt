package br.com.tetramoto.domain

enum class AdapterResult { CONFIRMED, FAILED, UNKNOWN, UNSUPPORTED }

fun interface AcceptAdapter {
    suspend fun accept(offer: Offer, scenario: MockScenario): AdapterResult
}

object MockAdapter : AcceptAdapter {
    fun fixtures(shift: Shift, now: Long, includeIncomplete: Boolean): List<Offer> {
        val prefix = "${shift.id}:${shift.batch}"
        return buildList {
            add(Offer("$prefix:ifood", Platform.IFOOD, 1850, 5200, 22, now + 180_000))
            add(Offer("$prefix:99food", Platform.FOOD99, 1300, 6800, 25, now + 240_000))
            add(Offer("$prefix:uber", Platform.UBER, 2300, 12_000, 38, now + 300_000))
            if (includeIncomplete) {
                add(Offer("$prefix:incomplete", Platform.IFOOD, 1500, 4500, null, now + 300_000))
            }
        }
    }

    override suspend fun accept(offer: Offer, scenario: MockScenario): AdapterResult = when (scenario) {
        MockScenario.CONFIRMED -> AdapterResult.CONFIRMED
        MockScenario.FAILED -> AdapterResult.FAILED
        MockScenario.UNKNOWN -> AdapterResult.UNKNOWN
        MockScenario.MANUAL -> AdapterResult.UNSUPPORTED
    }
}
