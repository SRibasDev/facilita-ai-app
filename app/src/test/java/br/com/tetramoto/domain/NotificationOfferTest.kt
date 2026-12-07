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

    private fun ifood(body: String) =
        NotificationOffer.parse(Platform.IFOOD, "k-$body", posted, "Nova entrega", body)!!

    @Test fun durationWithHoursIsConvertedToMinutes() {
        assertEquals(70, ifood("R$ 30,00 · 12 km · 1h 10min").minutes)
        assertEquals(65, ifood("R$ 30,00 · 12 km · 1 hora e 5 min").minutes)
        assertEquals(60, ifood("R$ 30,00 · 12 km · 1h").minutes)
        assertEquals(22, ifood("R$ 18,50 · 5,2 km · 22 minutos").minutes)
    }

    @Test fun clockTimesAreNotReadAsDuration() {
        assertEquals(15, ifood("R$ 18,50 · 3 km · 15 min · coleta até 18h30").minutes)
    }

    @Test fun distanceInMetersIsRead() {
        assertEquals(800, ifood("R$ 9,00 · 800 m · 6 min").meters)
        assertEquals(5_200, ifood("R$ 18,50 · 5,2 km · 22 min").meters)
        assertNull(ifood("R$ 18,50 · 30 km/h · 22 min").meters)
    }

    @Test fun payoutWithoutCentsOrWithThousandsIsRead() {
        assertEquals(1_800, ifood("R$ 18 · 5 km · 20 min").amountCents)
        assertEquals(105_000, ifood("R$ 1.050,00 · 5 km · 20 min").amountCents)
        assertEquals(1_850, ifood("R$ 18.50 · 5 km · 20 min").amountCents)
    }

    @Test fun actionMustExplicitlyMatchTheConfirmedDecision() {
        assertTrue(NotificationOffer.matchesAction(" Aceitar oferta ", OfferDecision.ACCEPT))
        assertTrue(NotificationOffer.matchesAction("Recusar pedido", OfferDecision.REJECT))
        assertFalse(NotificationOffer.matchesAction("Aceitar e pausar", OfferDecision.ACCEPT))
        assertFalse(NotificationOffer.matchesAction("Recusar", OfferDecision.ACCEPT))
    }
}
