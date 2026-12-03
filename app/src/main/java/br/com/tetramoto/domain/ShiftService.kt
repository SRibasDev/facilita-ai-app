package br.com.tetramoto.domain

import java.io.IOException
import java.util.UUID

class ShiftService(
    private val store: SessionStore,
    private val adapter: AcceptAdapter = MockAdapter,
    private val now: () -> Long = System::currentTimeMillis,
) {
    suspend fun startShift() {
        store.update { state ->
            if (state.shift != null) return@update state
            val at = now()
            val shift = Shift(UUID.randomUUID().toString(), at)
            state.copy(
                shift = shift,
                offers = MockAdapter.fixtures(shift, at, state.includeIncomplete),
                notice = null,
            )
        }
    }

    suspend fun generateOffers() {
        store.update { state ->
            val shift = state.shift ?: return@update state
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

    suspend fun configure(settings: VehicleSettings, scenario: MockScenario, includeIncomplete: Boolean) {
        require(settings.isValid)
        store.update {
            it.copy(settings = settings, scenario = scenario, includeIncomplete = includeIncomplete)
        }
    }

    suspend fun accept(offerId: String) {
        val token = UUID.randomUUID().toString()
        val reserved = store.update { previous ->
            val at = now()
            val state = previous.expire(at)
            if (state.locked) return@update state.copy(notice = Notice.ACTION_BLOCKED)
            if (state.shift == null || state.offers.none { it.id == offerId && it.availableAt(at) }) {
                return@update state.copy(notice = Notice.OFFER_UNAVAILABLE)
            }
            // Persist the reservation before invoking the adapter. An interrupted result is uncertain.
            state.copy(acceptance = Acceptance(token, offerId, AcceptanceStatus.PENDING), notice = null)
        }
        val pending = reserved.acceptance?.takeIf { it.token == token } ?: return
        val offer = reserved.offers.first { it.id == pending.offerId }
        val result = try {
            adapter.accept(offer, reserved.scenario)
        } catch (_: IOException) {
            AdapterResult.UNKNOWN
        }
        store.update { state ->
            if (state.acceptance != pending) return@update state
            val next = state.expire(now())
            when (result) {
                AdapterResult.CONFIRMED -> next.activate(offerId, now())
                AdapterResult.FAILED -> next.copy(acceptance = null, notice = Notice.ACCEPT_FAILED)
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
            if (confirmed) state.expire(at).activate(pending.offerId, at)
            else state.expire(at).copy(acceptance = null, notice = null)
        }
    }

    suspend fun reject(offerId: String) {
        store.update { previous ->
            val at = now()
            val state = previous.expire(at)
            if (state.locked) return@update state.copy(notice = Notice.ACTION_BLOCKED)
            if (state.offers.none { it.id == offerId && it.availableAt(at) }) {
                return@update state.copy(notice = Notice.OFFER_UNAVAILABLE)
            }
            state.changeStatus(offerId, OfferStatus.REJECTED).copy(notice = Notice.REJECTED)
        }
    }

    suspend fun complete() {
        store.update { state ->
            val active = state.active ?: return@update state
            val offer = state.offers.first { it.id == active.offerId }
            val delivery = Delivery(
                offerId = offer.id,
                platform = offer.platform,
                amountCents = offer.amountCents,
                meters = offer.meters,
                variableCostCents = offer.meters?.let { state.settings.costForDistance(it).toRoundedCents() },
                confirmedAt = active.confirmedAt,
                completedAt = now().coerceAtLeast(active.confirmedAt),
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

    private fun SessionState.expire(at: Long): SessionState =
        copy(offers = offers.map { offer ->
            if (offer.status == OfferStatus.AVAILABLE && offer.expiresAt <= at) {
                offer.copy(status = OfferStatus.EXPIRED)
            } else offer
        })

    private fun SessionState.activate(offerId: String, at: Long): SessionState =
        changeStatus(offerId, OfferStatus.ACCEPTED).copy(
            acceptance = null,
            active = ActiveDelivery(offerId, at),
            notice = null,
        )

    private fun SessionState.changeStatus(offerId: String, status: OfferStatus): SessionState =
        copy(offers = offers.map { if (it.id == offerId) it.copy(status = status) else it })
}
