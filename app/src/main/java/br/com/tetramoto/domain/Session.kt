package br.com.tetramoto.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

enum class Platform(val label: String) {
    IFOOD("iFood"), FOOD99("99Food"), UBER("Uber")
}

enum class OfferStatus { AVAILABLE, EXPIRED, REJECTED, ACCEPTED, COMPLETED, CANCELLED }
enum class AcceptanceStatus { PENDING, UNKNOWN, MANUAL }
enum class MockScenario { CONFIRMED, FAILED, UNKNOWN, MANUAL }
enum class ShiftMode { SIMULATION, NOTIFICATIONS }
enum class OfferDecision { ACCEPT, REJECT }

enum class Notice {
    OFFER_UNAVAILABLE, ACTION_BLOCKED, ACCEPT_FAILED, REJECT_FAILED, REJECTED, COMPLETED, CANCELLED, SHIFT_ENDED
}

@Serializable
data class AppPreferences(
    val platforms: Set<Platform> = emptySet(),
    val notificationActions: Boolean = false,
    val soundAlerts: Boolean = false,
    val floatingCard: Boolean = false,
    val home: String = "",
)

@Serializable
data class VehicleSettings(
    val fuelCentsPerLiter: Int = 620,
    val efficiencyTenths: Int = 350,
    val wearCentsPerKm: Int = 15,
    val dailyGoalCents: Int = 20_000,
) {
    val isValid: Boolean
        get() = fuelCentsPerLiter in 0..100_000 &&
            efficiencyTenths in 1..5_000 &&
            wearCentsPerKm in 0..100_000 &&
            dailyGoalCents in 1..10_000_000

    fun costCentsPerKm(): BigDecimal =
        fuelCentsPerLiter.toBigDecimal().divide(
            BigDecimal.valueOf(efficiencyTenths.toLong(), 1), MathContext.DECIMAL128
        ).add(wearCentsPerKm.toBigDecimal())

    fun costForDistance(meters: Int): BigDecimal =
        costCentsPerKm().multiply(BigDecimal.valueOf(meters.toLong(), 3))
}

@Serializable
data class Offer(
    val id: String,
    val platform: Platform,
    val amountCents: Int?,
    val meters: Int?,
    val minutes: Int?,
    val expiresAt: Long,
    val status: OfferStatus = OfferStatus.AVAILABLE,
    val notificationThread: String? = null,
) {
    fun availableAt(at: Long): Boolean = status == OfferStatus.AVAILABLE && expiresAt > at
}

@Serializable
data class Shift(
    val id: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val batch: Int = 1,
    val mode: ShiftMode = ShiftMode.SIMULATION,
)

@Serializable
data class Acceptance(
    val token: String,
    val offerId: String,
    val status: AcceptanceStatus,
    val decision: OfferDecision = OfferDecision.ACCEPT,
    val estimatedCostCents: Long? = null,
)

@Serializable
data class ActiveDelivery(
    val offerId: String,
    val confirmedAt: Long,
    val estimatedCostCents: Long? = null,
)

@Serializable
data class Delivery(
    val offerId: String,
    val platform: Platform,
    val amountCents: Int?,
    val meters: Int?,
    val variableCostCents: Long?,
    val confirmedAt: Long,
    val completedAt: Long,
    val region: String = "",
    val mode: ShiftMode = ShiftMode.SIMULATION,
)

@Serializable
data class SessionState(
    val settings: VehicleSettings = VehicleSettings(),
    val scenario: MockScenario = MockScenario.CONFIRMED,
    val includeIncomplete: Boolean = false,
    val shift: Shift? = null,
    val pastShifts: List<Shift> = emptyList(),
    val offers: List<Offer> = emptyList(),
    val acceptance: Acceptance? = null,
    val active: ActiveDelivery? = null,
    val deliveries: List<Delivery> = emptyList(),
    val notice: Notice? = null,
    val preferences: AppPreferences = AppPreferences(),
) {
    val locked: Boolean get() = active != null || acceptance != null
}

interface SessionStore {
    val states: Flow<SessionState>
    suspend fun update(change: (SessionState) -> SessionState): SessionState
}

data class Estimate(val profitCents: BigDecimal, val hourlyCents: BigDecimal)
data class RankedOffer(val offer: Offer, val estimate: Estimate?)

fun rankOffers(offers: List<Offer>, settings: VehicleSettings): List<RankedOffer> =
    offers.map { offer -> RankedOffer(offer, estimate(offer, settings)) }
        .sortedWith(compareByDescending<RankedOffer> { it.estimate?.hourlyCents }
            .thenBy { it.offer.expiresAt }
            .thenBy { it.offer.id })

private fun estimate(offer: Offer, settings: VehicleSettings): Estimate? {
    val amount = offer.amountCents?.takeIf { it >= 0 } ?: return null
    val distance = offer.meters?.takeIf { it >= 0 } ?: return null
    val minutes = offer.minutes?.takeIf { it > 0 } ?: return null
    val profit = amount.toBigDecimal().subtract(settings.costForDistance(distance))
    val hourly = profit.multiply(60.toBigDecimal()).divide(minutes.toBigDecimal(), MathContext.DECIMAL128)
    return Estimate(profit, hourly)
}

fun BigDecimal.toRoundedCents(): Long = setScale(0, RoundingMode.HALF_UP).longValueExact()
