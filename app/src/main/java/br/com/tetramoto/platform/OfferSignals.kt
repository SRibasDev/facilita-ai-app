package br.com.tetramoto.platform

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import br.com.tetramoto.MainActivity

object OfferSignals {
    const val OPEN_OFFERS = "br.com.tetramoto.OPEN_OFFERS"
    @Volatile var appVisible = false

    private val main = Handler(Looper.getMainLooper())
    private var overlay: View? = null
    private var windowManager: WindowManager? = null
    private var shownOffer: String? = null
    private val dismissLater = Runnable { dismiss() }

    fun play(context: Context): Boolean {
        val audio = context.getSystemService(AudioManager::class.java) ?: return false
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return false
        return try {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 65)
            val started = tone.startTone(ToneGenerator.TONE_PROP_ACK, 170)
            if (started) main.postDelayed({ tone.release() }, 250)
            else tone.release()
            started
        } catch (_: RuntimeException) {
            false
        }
    }

    fun showCard(context: Context, title: String, message: String, offerId: String? = null): Boolean {
        val app = context.applicationContext
        if (!Settings.canDrawOverlays(app)) return false
        dismiss()
        val windows = app.getSystemService(WindowManager::class.java) ?: return false
        val density = app.resources.displayMetrics.density
        val inset = (14 * density).toInt()
        val surface = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(inset, inset, inset, inset / 2)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 16 * density
                setColor(Color.rgb(26, 33, 27))
                setStroke((density + 0.5f).toInt(), Color.rgb(56, 70, 57))
            }
        }
        surface.addView(TextView(app).apply {
            text = title
            setTextColor(Color.rgb(184, 244, 107))
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
        })
        surface.addView(TextView(app).apply {
            text = message
            setTextColor(Color.rgb(242, 245, 240))
            textSize = 15f
            setPadding(0, inset / 3, 0, 0)
        })
        surface.addView(LinearLayout(app).apply {
            gravity = Gravity.END
            addView(Button(app).apply {
                text = "Fechar"
                setOnClickListener { dismiss() }
            })
            addView(Button(app).apply {
                text = "Ver oferta"
                setOnClickListener {
                    DeliveryApps.open(app, Intent(app, MainActivity::class.java)
                        .setAction(OPEN_OFFERS)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                    dismiss()
                }
            })
        })
        val width = minOf(app.resources.displayMetrics.widthPixels - inset * 2, (380 * density).toInt())
        if (width <= 0) return false
        val params = WindowManager.LayoutParams(
            width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = inset
            y = inset
        }
        return try {
            windows.addView(surface, params)
            windowManager = windows
            overlay = surface
            shownOffer = offerId
            main.postDelayed(dismissLater, 12_000)
            true
        } catch (_: WindowManager.BadTokenException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    fun dismiss() {
        main.removeCallbacks(dismissLater)
        val view = overlay
        val windows = windowManager
        overlay = null
        windowManager = null
        shownOffer = null
        if (view != null) {
            try {
                windows?.removeView(view)
            } catch (_: IllegalArgumentException) {
                // Android may have removed the window after revoking overlay permission.
            }
        }
    }

    fun dismissOffer(id: String) {
        if (shownOffer == id) dismiss()
    }
}
