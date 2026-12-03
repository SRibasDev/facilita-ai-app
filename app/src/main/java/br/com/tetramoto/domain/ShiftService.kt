package br.com.tetramoto.domain

import java.io.IOException
import java.util.UUID

fun interface ConnectedActions {
    fun send(offer: Offer, decision: OfferDecision, preferences: AppPreferences): AdapterResult
}

class ShiftService(
    private val store: SessionStore,
    private val adapter: AcceptAdapter = MockAdapter,
    private val connected: ConnectedActions = ConnectedActions { _, _, _ -> AdapterResult.UNSUPPORTED },
    private val now: () -> Long = System::currentTimeMillis,
) {
    suspend fun startShift(mode: ShiftMode = ShiftMode.SIMULATION) {
        store.update { state ->
            if (state.shift != null) return@update state
            val at = now()
            val shift = Shift(UUID.randomUUID().toString(), at, mode = mode)
            state.copy(
                shift = shift,
                offers = if (mode == ShiftMode.SIMULATION) MockAdapter.fixtures(shift, at, state.includeIncomplete)
                    else emptyList(),
                notice = null,
            )
        }
    }

    suspend fun generateOffers() {
        store.update { state ->
            val shift = state.shift?.takeIf { it.mode == ShiftMode.SIMULATION } ?: return@update state
            if (state.locked) return@update state.copy(notice = Notice.ACTION_BLOCKED)
            val next = shift.copy(batch = shift.batch + 1)
            state.copy(
                shift = next,
                offers = MockAdapter.fixtures(next, now(), state.includeIncomplete),
                notice = null,
            )
        }
    }

    suspend fun endShift() {
        store.update { state ->
            val shift = state.shift ?: return@update state
            if (state.locked) return@update state.copy(notice = Notice.ACTION_BLOCKED)
            state.copy(
                shift = null,
                pastShifts = state.pastShifts + shift.copy(endedAt = now().coerceAtLeast(shift.startedAt)),
                offers = emptyList(),
                notice = Notice.SHIFT_ENDED,
            )
        }
    }

    suspend fun configure(
        settings: VehicleSettings,
        scenario: MockScenario,
        includeIncomplete: Boolean,
        preferences: AppPreferences? = null,
    ) {
        require(settings.isValid)
        store.update { state ->
            val selected = preferences ?: state.preferences
            state.copy(
                settings = settings,
                scenario = scenario,
                includeIncomplete = includeIncomplete,
                preferences = selected,
                offers = state.offers.map { offer ->
                    if (offer.notificationThread != null && offer.status == OfferStatus.AVAILABLE &&
                        offer.platform !in selected.platforms
                    ) offer.copy(status = OfferStatus.EXPIRED) else offer
                },
            )
        }
    }

    suspend fun ingest(offer: Offer, postedAt: Long): Boolean {
        var inserted = false
        store.update { state ->
            val at = now()
            val shift = state.shift ?: return@update state
            if (shift.mode != ShiftMode.NOTIFICATIONS || postedAt < shift.startedAt ||
                offer.notificationThread == null || !offer.availableAt(at) ||
                offer.platform !in state.preferences.platforms
            ) return@update state

            val previous = state.offers.firstOrNull { it.id == offer.id }
            if (previous != null) {
                if (!previous.availableAt(at) || previous == offer || state.acceptance?.offerId == offer.id) {
                    return@update state
                }
                return@update state.copy(offers = state.offers.map { if (it.id == offer.id) offer else it })
            }

            val kept = state.offers.filter {
                it.expiresAt > at || it.id == state.active?.offerId || it.id == state.acceptance?.offerId
            }
            inserted = true
            state.copy(offers = kept.map {
                if (it.notificationThread == offer.notificationThread && it.status == OfferStatus.AVAILABLE) {
                    it.copy(status = OfferStatus.EXPIRED)
                } else it
            } + offer)
        }
        return inserted
    }

    suspend fun withdraw(offerId: String) {
        store.update { state ->
            state.copy(offers = state.offers.map {
                if (it.id == offerId && it.status == OfferStatus.AVAILABLE && it.notificationThread != null) {
                    it.copy(status = OfferStatus.EXPIRED)
                } else it
            })
        }
    }

    suspend fun invalidateNotifications() {
        store.update { state ->
            state.copy(offers = state.offers.map {
                if (it.notificationThread != null && it.status == OfferStatus.AVAILABLE) {
                    it.copy(status = OfferStatus.EXPIRED)
                } else it
            })
        }
    }

    suspend fun accept(offerId: String) = decide(offerId, OfferDecision.ACCEPT)

    suspend fun reject(offerId: String) = decide(offerId, OfferDecision.REJECT)

    private suspend fun decide(offerId: String, decision: OfferDecision) {
        val token = UUID.randomUUID().toString()
        val reserved = store.update { previous ->
            val at = now()
            val state = previous.expire(at)
            if (state.locked) return@update state.copy(notice = Notice.ACTION_BLOCKED)
            val offer = state.offers.firstOrNull { it.id == offerId && it.availableAt(at) }
            if (state.shift == null || offer == null) return@update state.copy(notice = Notice.OFFER_UNAVAILABLE)
            if (state.shift.mode == ShiftMode.SIMULATION && decision == OfferDecision.REJECT) {
                return@update state.changeStatus(offerId, OfferStatus.REJECTED).copy(notice = Notice.REJECTED)
            }

            // Persist the decision and quote before dispatch, so an interrupted request is never repeated blindly.
            state.copy(
                acceptance = Acceptance(token, offerId, AcceptanceStatus.PENDING, decision, state.costFor(offer)),
                notice = null,
            )
        }
        val pending = reserved.acceptance?.takeIf { it.token == token } ?: return
        val offer = reserved.offers.first { it.id == pending.offerId }
        val result = try {
            if (reserved.shift?.mode == ShiftMode.NOTIFICATIONS) {
                connected.send(offer, decision, reserved.preferences)
            } else adapter.accept(offer, reserved.scenario)
        } catch (_: IOException) {
            AdapterResult.UNKNOWN
        }
        store.update { state ->
            if (state.acceptance != pending) return@update state
            val at = now()
            val next = state.expire(at)
            when (result) {
                AdapterResult.CONFIRMED -> next.confirm(pending, at)
                AdapterResult.FAILED -> next.copy(
                    acceptance = null,
                    notice = if (decision == OfferDecision.ACCEPT) Notice.ACCEPT_FAILED else Notice.REJECT_FAILED,
                )
                AdapterResult.UNKNOWN -> next.copy(acceptance = pending.copy(status = AcceptanceStatus.UNKNOWN))
                AdapterResult.UNSUPPORTED -> next.copy(acceptance = pending.copy(status = AcceptanceStatus.MANUAL))
            }
        }
    }

    suspend fun recoverInterrupted() {
        store.update { state ->
            val pending = state.acceptance?.takeIf { it.status == AcceptanceStatus.PENDING }
                ?: return@update state
            state.copy(acceptance = pending.copy(status = AcceptanceStatus.UNKNOWN))
        }
    }

    suspend fun reconcile(confirmed: Boolean) {
        store.update { state ->
            val pending = state.acceptance?.takeUnless { it.status == AcceptanceStatus.PENDING }
                ?: return@update state
            val at = now()
            if (confirmed) state.expire(at).confirm(pending, at)
            else state.expire(at).copy(acceptance = null, notice = null)
        }
    }

    suspend fun complete(region: String = "") {
        store.update { state ->
            val active = state.active ?: return@update state
            val offer = state.offers.first { it.id == active.offerId }
            val delivery = Delivery(
                offerId = offer.id,
                platform = offer.platform,
                amountCents = offer.amountCents,
                meters = offer.meters,
                variableCostCents = active.estimatedCostCents ?: state.costFor(offer),
                confirmedAt = active.confirmedAt,
                completedAt = now().coerceAtLeast(active.confirmedAt),
                region = region.trim().take(96),
                mode = state.shift?.mode ?: ShiftMode.SIMULATION,
            )
            state.changeStatus(offer.id, OfferStatus.COMPLETED).copy(
                deliveries = state.deliveries + delivery,
                active = null,
                notice = Notice.COMPLETED,
            )
        }
    }

    suspend fun cancel() {
        store.update { state ->
            val active = state.active ?: return@update state
            state.changeStatus(active.offerId, OfferStatus.CANCELLED).copy(active = null, notice = Notice.CANCELLED)
        }
    }

    suspend fun clearNotice() {
        store.update { it.copy(notice = null) }
    }

    private fun SessionState.costFor(offer: Offer): Long? =
        offer.meters?.let { settings.costForDistance(it).toRoundedCents() }

    private fun SessionState.expire(at: Long): SessionState =
        copy(offers = offers.map { offer ->
            if (offer.status == OfferStatus.AVAILABLE && offer.expiresAt <= at) {
                offer.copy(status = OfferStatus.EXPIRED)
            } else offer
        })

    private fun SessionState.confirm(pending: Acceptance, at: Long): SessionState {
        if (pending.decision == OfferDecision.REJECT) {
            return changeStatus(pending.offerId, OfferStatus.REJECTED).copy(acceptance = null, notice = Notice.REJECTED)
        }
        return changeStatus(pending.offerId, OfferStatus.ACCEPTED).copy(
            acceptance = null,
            active = ActiveDelivery(pending.offerId, at, pending.estimatedCostCents),
            notice = null,
        )
    }

    private fun SessionState.changeStatus(offerId: String, status: OfferStatus): SessionState =
        copy(offers = offers.map { if (it.id == offerId) it.copy(status = status) else it })
}
