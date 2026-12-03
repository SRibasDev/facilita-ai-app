package br.com.tetramoto.domain

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.*
import org.junit.Test

class ShiftServiceTest {
    @Test
    fun comparesDefaultOffersByEstimatedHourlyProfit() = runBlocking {
        val (store, _) = fixture()
        val ranked = rankOffers(store.current.offers, store.current.settings)
        assertEquals(listOf(Platform.IFOOD, Platform.UBER, Platform.FOOD99), ranked.map { it.offer.platform })
        val first = ranked.first().estimate!!
        assertEquals(1680L, first.profitCents.toRoundedCents())
        assertEquals(4582L, first.hourlyCents.toRoundedCents())
    }

    @Test
    fun costsCanRerankOffersAndIncompleteOfferIsUnranked() = runBlocking {
        val (store, service) = fixture()
        service.configure(VehicleSettings(wearCentsPerKm = 700), MockScenario.CONFIRMED, true)
        service.generateOffers()
        val ranked = rankOffers(store.current.offers, store.current.settings)
        assertEquals(listOf(Platform.IFOOD, Platform.FOOD99, Platform.UBER), ranked.take(3).map { it.offer.platform })
        assertEquals(1850, ranked.first().offer.amountCents)
        assertTrue(ranked.first().estimate!!.hourlyCents.signum() < 0)
        assertNull(ranked.last().estimate)
    }

    @Test
    fun confirmedAcceptAndCompletionAreExclusiveAndCountedOnce() = runBlocking {
        val (store, service) = fixture()
        val first = store.current.offers.first()
        service.accept(first.id)
        service.accept(store.current.offers.last().id)
        assertEquals(first.id, store.current.active?.offerId)
        assertEquals(2, store.current.offers.count { it.status == OfferStatus.AVAILABLE })
        service.complete()
        service.complete()
        assertEquals(1, store.current.deliveries.size)
        assertEquals(5200, store.current.deliveries.single().meters)
        assertEquals(1850, store.current.deliveries.single().amountCents)
        assertEquals(170L, store.current.deliveries.single().variableCostCents)
        assertNull(store.current.active)
    }

    @Test
    fun rejectingOneOfferKeepsTheOthersAvailable() = runBlocking {
        val (store, service) = fixture()
        val first = store.current.offers.first()
        service.reject(first.id)
        assertEquals(OfferStatus.REJECTED, store.current.offers.first().status)
        assertEquals(2, store.current.offers.count { it.status == OfferStatus.AVAILABLE })
    }

    @Test
    fun failureLeavesOffersAvailableAndDoesNotCreateDelivery() = runBlocking {
        val (store, service) = fixture()
        service.configure(store.current.settings, MockScenario.FAILED, false)
        service.accept(store.current.offers.first().id)
        assertEquals(Notice.ACCEPT_FAILED, store.current.notice)
        assertTrue(store.current.offers.all { it.status == OfferStatus.AVAILABLE })
        assertNull(store.current.active)
        assertNull(store.current.acceptance)
    }

    @Test
    fun unknownResultBlocksNewActionsUntilReconciliation() = runBlocking {
        val (store, service) = fixture()
        service.configure(store.current.settings, MockScenario.UNKNOWN, false)
        val first = store.current.offers.first().id
        service.accept(first)
        service.accept(store.current.offers.last().id)
        service.endShift()
        assertNotNull(store.current.shift)
        assertEquals(first, store.current.acceptance?.offerId)
        assertEquals(AcceptanceStatus.UNKNOWN, store.current.acceptance?.status)
        assertNull(store.current.active)
        service.reconcile(confirmed = false)
        assertNull(store.current.acceptance)
        assertTrue(store.current.offers.all { it.status == OfferStatus.AVAILABLE })
    }

    @Test
    fun manualHandoffRequiresExplicitConfirmation() = runBlocking {
        val (store, service) = fixture()
        service.configure(store.current.settings, MockScenario.MANUAL, false)
        val first = store.current.offers.first().id
        service.accept(first)
        assertEquals(AcceptanceStatus.MANUAL, store.current.acceptance?.status)
        assertNull(store.current.active)
        service.reconcile(confirmed = true)
        assertEquals(first, store.current.active?.offerId)
    }

    @Test
    fun acceptanceAtExactExpiryIsRejected() = runBlocking {
        val clock = FakeClock()
        val (store, service) = fixture(clock)
        val first = store.current.offers.first()
        clock.value = first.expiresAt
        service.accept(first.id)
        assertNull(store.current.active)
        assertEquals(OfferStatus.EXPIRED, store.current.offers.first().status)
        assertEquals(Notice.OFFER_UNAVAILABLE, store.current.notice)
    }

    @Test(timeout = 5000)
    fun duplicateAndConcurrentAcceptsDoNotRepeatAdapterCommand() = runBlocking {
        val entered = CompletableDeferred<String>()
        val finish = CompletableDeferred<Unit>()
        val adapter = AcceptAdapter { offer, _ ->
            check(entered.complete(offer.id))
            finish.await()
            AdapterResult.CONFIRMED
        }
        val (store, service) = fixture(adapter = adapter)
        val first = store.current.offers.first().id
        val last = store.current.offers.last().id
        val accepting = async { service.accept(first) }
        assertEquals(first, entered.await())
        service.accept(first)
        service.accept(last)
        assertEquals(AcceptanceStatus.PENDING, store.current.acceptance?.status)
        finish.complete(Unit)
        accepting.await()
        assertEquals(first, store.current.active?.offerId)
    }

    @Test
    fun interruptedPendingActionRecoversAsUnknown() = runBlocking {
        val (store, service) = fixture()
        val id = store.current.offers.first().id
        store.update { it.copy(acceptance = Acceptance("interrompida", id, AcceptanceStatus.PENDING)) }
        service.recoverInterrupted()
        assertEquals(AcceptanceStatus.UNKNOWN, store.current.acceptance?.status)
        assertNull(store.current.active)
    }

    @Test
    fun closingShiftPreservesHistoryAndFollowingShiftGetsNewOfferIds() = runBlocking {
        val clock = FakeClock()
        val (store, service) = fixture(clock)
        val previousIds = store.current.offers.map { it.id }
        service.accept(previousIds.first())
        service.complete()
        clock.value += 120_000
        service.endShift()
        service.startShift()
        assertTrue(previousIds.intersect(store.current.offers.map { it.id }.toSet()).isEmpty())
        assertEquals(1, store.current.deliveries.size)
        assertEquals(1, store.current.pastShifts.size)
    }

    private suspend fun fixture(
        clock: FakeClock = FakeClock(),
        adapter: AcceptAdapter = MockAdapter,
    ): Pair<MemoryStore, ShiftService> {
        val store = MemoryStore()
        val service = ShiftService(store, adapter) { clock.value }
        service.startShift()
        return store to service
    }

    private class FakeClock(var value: Long = 1_800_000_000_000L)

    private class MemoryStore : SessionStore {
        override val states = MutableStateFlow(SessionState())
        val current get() = states.value
        private val mutex = Mutex()

        override suspend fun update(change: (SessionState) -> SessionState) = mutex.withLock {
            change(current).also { states.value = it }
        }
    }
}
