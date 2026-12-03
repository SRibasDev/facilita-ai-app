package br.com.tetramoto.domain

import java.math.BigDecimal
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

object NotificationOffer {
    private const val LOCAL_WINDOW_MS = 120_000L
    private val accents = Regex("\\p{M}+")
    private val deliveryWords = Regex("""\b(entrega|pedido|rota|99food|uber eats)\b""")
    private val offerWords = Regex(
        """\b(nov[ao] (oferta|entrega|pedido|rota|solicitacao)|recebeu uma (oferta|rota|entrega)|oferta de entrega|entrega disponivel|rota disponivel|pedido disponivel|solicitacao de entrega|convite de entrega)\b"""
    )
    private val finishedWords = Regex(
        """\b((entrega|rota|oferta|pedido) (cancelad[ao]|concluid[ao]|aceit[ao]|recusad[ao]|expirad[ao]))\b"""
    )
    private val payout = Regex("""R\$\s*(\d{1,4}[.,]\d{2})(?![\d.,])""", RegexOption.IGNORE_CASE)
    private val distance = Regex("""(?<![\d.,])(\d{1,3}(?:[.,]\d{1,3})?)\s*km\b(?!\s*/)""", RegexOption.IGNORE_CASE)
    private val length = Regex("""(?<![\d.,])(\d{1,3})\s*min(?:utos?)?\b""", RegexOption.IGNORE_CASE)

    fun parse(platform: Platform, key: String, postedAt: Long, title: String, body: String): Offer? {
        if (key.isBlank() || postedAt <= 0) return null
        val content = title.take(200) + "\n" + body.take(900)
        val words = normalize(content)
        if (!offerWords.containsMatchIn(words) || finishedWords.containsMatchIn(words) ||
            (platform != Platform.IFOOD && !deliveryWords.containsMatchIn(words))
        ) return null

        val amount = payout.findAll(content).map { it.groupValues[1].toScaledInt(2) }
            .distinct().singleOrNull()?.takeIf { it > 0 }
        val meters = distance.findAll(content).map { it.groupValues[1].toScaledInt(3) }
            .distinct().singleOrNull()
        val minutes = length.findAll(content).map { it.groupValues[1].toInt() }
            .distinct().singleOrNull()?.takeIf { it > 0 }
        val thread = digest("${platform.name}:$key")
        return Offer(
            id = id(platform, key, postedAt),
            platform = platform,
            amountCents = amount,
            meters = meters,
            minutes = minutes,
            expiresAt = postedAt + LOCAL_WINDOW_MS,
            notificationThread = thread,
        )
    }

    fun id(platform: Platform, key: String, postedAt: Long): String =
        "android:" + digest("${platform.name}:$key:$postedAt")

    fun matchesAction(label: String, decision: OfferDecision): Boolean = when (decision) {
        OfferDecision.ACCEPT -> normalize(label) in setOf("aceitar", "aceitar oferta", "aceitar entrega", "aceitar pedido")
        OfferDecision.REJECT -> normalize(label) in setOf("recusar", "recusar oferta", "recusar entrega", "recusar pedido")
    }

    private fun normalize(text: String): String =
        Normalizer.normalize(text.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(accents, "")

    private fun digest(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).joinToString("") { "%02x".format(it) }

    private fun String.toScaledInt(scale: Int): Int = BigDecimal(replace(',', '.')).movePointRight(scale).intValueExact()
}
