package com.franckrj.respawnirc.utils

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.ImageDecoder
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Animatable
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Spanned
import android.text.style.ImageSpan
import android.view.View
import android.widget.TextView
import androidx.annotation.RequiresApi
import com.franckrj.respawnirc.R
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Animation des smileys : les images embarquées dans l'appli sont fixes (une seule image par fichier), on télécharge donc
 * une fois le GIF d'origine de chaque smiley sur JVC, on le garde en cache, et on l'affiche en animation (Android 9 et plus).
 */
object SmileyAnimator {
    private const val SMILEY_URL = "https://image.jeuxvideo.com/smileys_img/"
    private const val MAX_GIF_BYTES = 1_000_000
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val knownAnimated = ConcurrentHashMap<String, Boolean>()
    private val pendingListeners = HashMap<String, MutableList<(File?) -> Unit>>()
    private var cacheDir: File? = null

    fun init(context: Context) {
        if (cacheDir == null) {
            cacheDir = File(context.applicationContext.cacheDir, "smileys_anim").apply { mkdirs() }
        }
    }

    fun isEnabled(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                PrefsManager.getBool(PrefsManager.BoolPref.Names.ANIMATE_SMILEYS)
    }

    /** À appeler depuis le thread principal. listener reçoit le GIF animé en cache, ou null si le smiley est fixe/indisponible. */
    fun requestAnimatedFile(smileyId: String, listener: (File?) -> Unit) {
        val dir = cacheDir
        if (dir == null || knownAnimated[smileyId] == false) {
            listener(null)
            return
        }

        val file = File(dir, "$smileyId.gif")
        if (knownAnimated[smileyId] == true && file.exists()) {
            listener(file)
            return
        }

        val alreadyPending = pendingListeners[smileyId]
        if (alreadyPending != null) {
            alreadyPending.add(listener)
            return
        }

        pendingListeners[smileyId] = mutableListOf(listener)
        executor.execute {
            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) prepareFile(dir, smileyId) else null
            mainHandler.post {
                pendingListeners.remove(smileyId)?.forEach { it(result) }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun prepareFile(dir: File, smileyId: String): File? {
        val file = File(dir, "$smileyId.gif")
        val staticMarker = File(dir, "$smileyId.static")

        if (staticMarker.exists()) {
            knownAnimated[smileyId] = false
            return null
        }

        if (!file.exists() && !download(smileyId, file)) {
            // Échec réseau : on ne retient rien, on réessaiera plus tard.
            return null
        }

        val isAnimated = try {
            ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) is AnimatedImageDrawable
        } catch (_: Exception) {
            false
        }

        return if (isAnimated) {
            knownAnimated[smileyId] = true
            file
        } else {
            try {
                staticMarker.createNewFile()
            } catch (_: Exception) {
                // pas grave
            }
            file.delete()
            knownAnimated[smileyId] = false
            null
        }
    }

    private fun download(smileyId: String, target: File): Boolean {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL("$SMILEY_URL$smileyId.gif").openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android) RespawnNeo")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return false
            }

            val temporaryFile = File(target.parentFile, target.name + ".tmp")
            connection.inputStream.use { input ->
                temporaryFile.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) {
                            break
                        }
                        total += count
                        if (total > MAX_GIF_BYTES) {
                            temporaryFile.delete()
                            return false
                        }
                        output.write(buffer, 0, count)
                    }
                }
            }
            return temporaryFile.renameTo(target)
        } catch (_: Exception) {
            return false
        } finally {
            connection?.disconnect()
        }
    }

    // ---------- Liaison avec les TextView ----------

    private class Binding(val textView: TextView, val drawables: List<AnimatedSmileyDrawable>) :
        Drawable.Callback, View.OnAttachStateChangeListener {
        override fun invalidateDrawable(who: Drawable) {
            textView.invalidate()
        }

        override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
            textView.postDelayed(what, maxOf(0L, `when` - SystemClock.uptimeMillis()))
        }

        override fun unscheduleDrawable(who: Drawable, what: Runnable) {
            textView.removeCallbacks(what)
        }

        override fun onViewAttachedToWindow(v: View) {
            drawables.forEach { it.start() }
        }

        override fun onViewDetachedFromWindow(v: View) {
            drawables.forEach { it.stop() }
        }
    }

    private fun unbind(textView: TextView) {
        val oldBinding = textView.getTag(R.id.smiley_animation_binding) as? Binding ?: return
        textView.removeOnAttachStateChangeListener(oldBinding)
        oldBinding.drawables.forEach {
            it.stop()
            it.callback = null
        }
        textView.setTag(R.id.smiley_animation_binding, null)
    }

    /** À appeler à chaque fois que le texte d'une TextView de message vient d'être défini. */
    fun bind(textView: TextView) {
        unbind(textView)
        if (!isEnabled()) {
            return
        }

        val text = textView.text as? Spanned ?: return
        val drawables = text.getSpans(0, text.length, ImageSpan::class.java)
            .mapNotNull { it.drawable as? AnimatedSmileyDrawable }
            .distinct()
        if (drawables.isEmpty()) {
            return
        }

        val binding = Binding(textView, drawables)
        textView.setTag(R.id.smiley_animation_binding, binding)
        textView.addOnAttachStateChangeListener(binding)
        drawables.forEach { it.callback = binding }
        if (textView.isAttachedToWindow) {
            drawables.forEach { it.start() }
        }
    }
}

/** Smiley affiché fixe d'abord, puis animé dès que son GIF d'origine est disponible. */
class AnimatedSmileyDrawable(private val staticDrawable: Drawable, private val smileyId: String) : Drawable() {
    private var animatedDrawable: Drawable? = null
    private var isStarted = false

    private val childCallback = object : Drawable.Callback {
        override fun invalidateDrawable(who: Drawable) {
            invalidateSelf()
        }

        override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
            scheduleSelf(what, `when`)
        }

        override fun unscheduleDrawable(who: Drawable, what: Runnable) {
            unscheduleSelf(what)
        }
    }

    override fun draw(canvas: Canvas) {
        (animatedDrawable ?: staticDrawable).draw(canvas)
    }

    override fun onBoundsChange(bounds: Rect) {
        staticDrawable.bounds = bounds
        animatedDrawable?.bounds = bounds
    }

    override fun getIntrinsicWidth(): Int = staticDrawable.intrinsicWidth

    override fun getIntrinsicHeight(): Int = staticDrawable.intrinsicHeight

    override fun setAlpha(alpha: Int) {
        staticDrawable.alpha = alpha
        animatedDrawable?.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        staticDrawable.colorFilter = colorFilter
        animatedDrawable?.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    fun start() {
        isStarted = true
        val current = animatedDrawable
        if (current is Animatable) {
            if (!current.isRunning) {
                current.start()
            }
            return
        }

        SmileyAnimator.requestAnimatedFile(smileyId) { file ->
            if (file != null && isStarted && animatedDrawable == null) {
                createAnimatedDrawable(file)
            }
        }
    }

    fun stop() {
        isStarted = false
        (animatedDrawable as? Animatable)?.stop()
    }

    private fun createAnimatedDrawable(file: File) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return
        }

        try {
            val decoded = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file))
            if (decoded is AnimatedImageDrawable) {
                decoded.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                decoded.bounds = bounds
                decoded.callback = childCallback
                animatedDrawable = decoded
                decoded.start()
                invalidateSelf()
            }
        } catch (_: Exception) {
            // on reste sur l'image fixe
        }
    }
}
