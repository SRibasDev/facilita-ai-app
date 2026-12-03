package br.com.tetramoto.platform

import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import br.com.tetramoto.domain.Platform

object DeliveryApps {
    private val packages = mapOf(
        Platform.IFOOD to "br.com.ifood.driver.app",
        Platform.FOOD99 to "com.app99.driver",
        Platform.UBER to "com.ubercab.driver",
    )

    fun platform(packageName: String): Platform? =
        packages.entries.firstOrNull { it.value == packageName }?.key

    fun notificationsAllowed(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val component = ComponentName(context, OfferNotificationListener::class.java)
            context.getSystemService(NotificationManager::class.java)
                ?.isNotificationListenerAccessGranted(component) == true
        } else {
            context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
        }

    fun open(context: Context, platform: Platform): Boolean {
        val launch = context.packageManager.getLaunchIntentForPackage(packages.getValue(platform)) ?: return false
        return open(context, launch)
    }

    fun showMap(context: Context, place: String): Boolean {
        val query = Uri.encode(place)
        return open(context, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$query"))) ||
            open(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=$query")))
    }

    fun navigate(context: Context, place: String): Boolean {
        val query = Uri.encode(place)
        return open(context, Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$query"))) ||
            open(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$query")))
    }

    fun open(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
