package br.com.tetramoto.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationOfferTest {
    private val posted = 1_800_000_000_000L

    @Test fun normalizesAPricedDeliveryOfferWithoutKeepingNotificationText() {
        val offer = NotificationOffer.parse(
            Platform.IFOOD, "system-key", posted, "Nova entrega",
            "R$ 18,50 · 5,2 km · 22 min · endereço de teste",
        )!!
        assertEquals(1_850, offer.amountCents)
        assertEquals(5_200, offer.meters)
        assertEquals(22, offer.minutes)
        assertEquals(posted + 120_000, offer.expiresAt)
        assertFalse(offer.toString().contains("endereço"))
        assertFalse(offer.toString().contains("system-key"))
    }

    @Test fun ignoresPassengerRidesAndExpiredMessagesAndLeavesAmbiguousPaymentsUnknown() {
        assertNull(NotificationOffer.parse(
            Platform.FOOD99, "one", posted, "Nova corrida", "R$ 18,50 · 5,2 km · 22 min",
        ))
        assertNull(NotificationOffer.parse(
            Platform.UBER, "two", posted, "Oferta expirada", "Nova entrega R$ 18,50",
        ))
        val offer = NotificationOffer.parse(
            Platform.IFOOD, "three", posted, "Nova entrega", "De R$ 18,50 a R$ 22,00",
        )!!
        assertNull(offer.amountCents)
        assertNull(rankOffers(listOf(offer), VehicleSettings()).single().estimate)
    }

    @Test fun missingDistanceAndTimeStayUnknown() {
        val offer = NotificationOffer.parse(
            Platform.UBER, "four", posted, "Nova solicitação de entrega", "R$ 13,00",
        )!!
        assertNull(offer.meters)
        assertNull(offer.minutes)
        assertNull(rankOffers(listOf(offer), VehicleSettings()).single().estimate)
    }

    @Test fun actionMustExplicitlyMatchTheConfirmedDecision() {
        assertTrue(NotificationOffer.matchesAction(" Aceitar oferta ", OfferDecision.ACCEPT))
        assertTrue(NotificationOffer.matchesAction("Recusar pedido", OfferDecision.REJECT))
        assertFalse(NotificationOffer.matchesAction("Aceitar e pausar", OfferDecision.ACCEPT))
        assertFalse(NotificationOffer.matchesAction("Recusar", OfferDecision.ACCEPT))
    }
}
