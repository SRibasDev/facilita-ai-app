package br.com.tetramoto.platform

import android.app.Notification
import android.app.PendingIntent
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import br.com.tetramoto.data.DeviceSessionStore
import br.com.tetramoto.domain.AdapterResult
import br.com.tetramoto.domain.AppPreferences
import br.com.tetramoto.domain.ConnectedActions
import br.com.tetramoto.domain.NotificationOffer
import br.com.tetramoto.domain.Offer
import br.com.tetramoto.domain.OfferDecision
import br.com.tetramoto.domain.ShiftMode
import br.com.tetramoto.domain.ShiftService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.IOException
import java.text.NumberFormat
import java.util.Locale

class OfferNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store by lazy { DeviceSessionStore(applicationContext) }
    private val shifts by lazy { ShiftService(store) }

    override fun onListenerConnected() {
        live = this
        visibleNotifications().forEach(::onNotificationPosted)
    }

    override fun onListenerDisconnected() {
        if (live != this) return
        live = null
        OfferSignals.dismiss()
        observe {
            if (live == null) shifts.invalidateNotifications()
        }
    }

    override fun onDestroy() {
        if (live == this) {
            live = null
            OfferSignals.dismiss()
        }
        scope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val platform = DeliveryApps.platform(sbn.packageName) ?: return
        observe {
            val session = store.states.first()
            if (session.shift?.mode != ShiftMode.NOTIFICATIONS || platform !in session.preferences.platforms) return@observe
            val offer = readOffer(sbn)
            if (offer == null) {
                shifts.withdraw(NotificationOffer.id(platform, sbn.key, sbn.postTime))
                return@observe
            }
            if (!shifts.ingest(offer, sbn.postTime)) return@observe

            val current = store.states.first()
            if (current.shift?.mode != ShiftMode.NOTIFICATIONS || current.locked ||
                platform !in current.preferences.platforms
            ) return@observe
            if (current.preferences.soundAlerts) OfferSignals.play(this@OfferNotificationListener)
            if (current.preferences.floatingCard && !OfferSignals.appVisible) {
                val value = offer.amountCents?.let { amount ->
                    NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"))
                        .format(amount.toBigDecimal().movePointLeft(2))
                } ?: "Abra a oferta para conferir o valor."
                OfferSignals.showCard(this@OfferNotificationListener, "Oferta · ${platform.label}", value, offer.id)
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val platform = DeliveryApps.platform(sbn.packageName) ?: return
        val id = NotificationOffer.id(platform, sbn.key, sbn.postTime)
        OfferSignals.dismissOffer(id)
        observe { shifts.withdraw(id) }
    }

    private fun observe(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (_: IOException) {
                // Leave the notification unchanged when local storage is unavailable.
            }
        }
    }

    private fun visibleNotifications(): List<StatusBarNotification> = try {
        activeNotifications?.toList() ?: emptyList()
    } catch (_: SecurityException) {
        emptyList()
    }

    private fun readOffer(sbn: StatusBarNotification): Offer? {
        val platform = DeliveryApps.platform(sbn.packageName) ?: return null
        val notification = sbn.notification
        if (sbn.isOngoing || notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        val extras = notification.extras ?: return null
        return NotificationOffer.parse(
            platform = platform,
            key = sbn.key,
            postedAt = sbn.postTime,
            title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
            body = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty(),
        )
    }

    private fun send(offer: Offer, decision: OfferDecision, preferences: AppPreferences): AdapterResult {
        if (offer.amountCents == null || !preferences.notificationActions || offer.platform !in preferences.platforms ||
            !offer.availableAt(System.currentTimeMillis()) || !DeliveryApps.notificationsAllowed(this)
        ) return AdapterResult.UNSUPPORTED

        val source = visibleNotifications().firstOrNull {
            DeliveryApps.platform(it.packageName) == offer.platform && readOffer(it) == offer
        } ?: return AdapterResult.UNSUPPORTED
        val action = source.notification.actions.orEmpty().filter {
            NotificationOffer.matchesAction(it.title?.toString().orEmpty(), decision) &&
                it.remoteInputs.isNullOrEmpty() && it.dataOnlyRemoteInputs.isNullOrEmpty() &&
                it.actionIntent?.creatorPackage == source.packageName &&
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || it.actionIntent.isImmutable)
        }.singleOrNull() ?: return AdapterResult.UNSUPPORTED

        return try {
            action.actionIntent.send()
            AdapterResult.UNKNOWN
        } catch (_: PendingIntent.CanceledException) {
            AdapterResult.UNSUPPORTED
        } catch (_: SecurityException) {
            AdapterResult.UNSUPPORTED
        }
    }

    companion object {
        @Volatile private var live: OfferNotificationListener? = null
        val actions = ConnectedActions { offer, decision, settings ->
            live?.send(offer, decision, settings) ?: AdapterResult.UNSUPPORTED
        }
    }
}
