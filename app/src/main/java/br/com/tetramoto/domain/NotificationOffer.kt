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
    // Aceita "R$ 18,50", "R$ 18", "R$ 1.050,00" e o formato antigo "R$ 18.50".
    private val payout = Regex(
        """R\$\s*((?:\d{1,3}\.\d{3}|\d{1,4})(?:,\d{2})?|\d{1,4}\.\d{2})(?![\d.,])""",
        RegexOption.IGNORE_CASE,
    )
    private val dotDecimal = Regex("""\d{1,4}\.\d{2}""")
    // Grupo 1 = quilômetros ("5,2 km"); grupo 2 = metros inteiros ("800 m").
    private val distance = Regex(
        """(?<![\d.,])(?:(\d{1,3}(?:[.,]\d{1,3})?)\s*km|(\d{1,4})\s*m)\b(?!\s*/)""",
        RegexOption.IGNORE_CASE,
    )
    // Grupos 1 e 2 = "1h 10min" / "1 hora e 5 min"; grupo 3 = só minutos ("22 min").
    private val length = Regex(
        """(?<![\d.,:])(?:(\d)\s*h(?:oras?|rs?)?(?:\s*(?:e\s*)?(\d{1,2})\s*min(?:utos?)?)?|(\d{1,3})\s*min(?:utos?)?)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(platform: Platform, key: String, postedAt: Long, title: String, body: String): Offer? {
        if (key.isBlank() || postedAt <= 0) return null
        val content = title.take(200) + "\n" + body.take(900)
        val words = normalize(content)
        if (!offerWords.containsMatchIn(words) || finishedWords.containsMatchIn(words) ||
            (platform != Platform.IFOOD && !deliveryWords.containsMatchIn(words))
        ) return null

        val amount = payout.findAll(content).map { it.groupValues[1].toCents() }
            .distinct().singleOrNull()?.takeIf { it > 0 }
        val meters = distance.findAll(content).map { match ->
            val (km, m) = match.destructured
            if (km.isNotEmpty()) km.toScaledInt(3) else m.toInt()
        }.distinct().singleOrNull()
        val minutes = length.findAll(content).map { match ->
            val (hours, extra, onlyMinutes) = match.destructured
            if (hours.isNotEmpty()) hours.toInt() * 60 + (extra.toIntOrNull() ?: 0) else onlyMinutes.toInt()
        }.distinct().singleOrNull()?.takeIf { it > 0 }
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

    private fun String.toCents(): Int {
        val decimal = when {
            ',' in this -> replace(".", "").replace(',', '.')
            dotDecimal.matches(this) -> this
            else -> replace(".", "")
        }
        return BigDecimal(decimal).movePointRight(2).intValueExact()
    }
}
