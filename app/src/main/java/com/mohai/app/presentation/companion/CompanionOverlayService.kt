package com.mohai.app.presentation.companion

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.util.DisplayMetrics
import android.util.Log
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import android.widget.Toast
import com.mohai.app.MainActivity
import kotlin.math.abs

/**
 * SceneView pauses its render loop unless its LifecycleOwner is RESUMED.
 * A Service lifecycle only reaches STARTED, so the overlay needs its own
 * visible-window lifecycle while the system overlay is attached.
 */
private class OverlayWindowLifecycleOwner : androidx.lifecycle.LifecycleOwner {
    override val lifecycle = LifecycleRegistry(this)

    fun moveToResumed() {
        if (lifecycle.currentState == Lifecycle.State.INITIALIZED) {
            lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        }
        if (lifecycle.currentState == Lifecycle.State.CREATED) {
            lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START)
        }
        if (lifecycle.currentState == Lifecycle.State.STARTED) {
            lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
    }

    fun moveToDestroyed() {
        if (lifecycle.currentState == Lifecycle.State.RESUMED) {
            lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        }
        if (lifecycle.currentState == Lifecycle.State.STARTED) {
            lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
        if (lifecycle.currentState == Lifecycle.State.CREATED) {
            lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
    }
}

/**
 * User-started system overlay. It does not access the camera or microphone.
 * The visible close control and the in-app stop button both stop this service.
 */
class CompanionOverlayService : LifecycleService(), SavedStateRegistryOwner, ViewModelStoreOwner {

    // A Service is a LifecycleOwner, but unlike ComponentActivity it does not
    // expose SavedStateRegistryOwner or ViewModelStoreOwner. ComposeView requires
    // all three owners in its View tree, including when hosted by WindowManager.
    private val savedStateController by lazy(LazyThreadSafetyMode.NONE) {
        SavedStateRegistryController.create(this)
    }
    private val overlayViewModelStore = ViewModelStore()
    private val overlayLifecycleOwner = OverlayWindowLifecycleOwner()

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    override val viewModelStore: ViewModelStore
        get() = overlayViewModelStore

    private lateinit var windowManager: WindowManager
    private var overlayView: View? = null
    private var overlayParams: WindowManager.LayoutParams? = null

    override fun onCreate() {
        // Match ComponentActivity's SavedStateRegistry initialization order.
        savedStateController.performAttach()
        super.onCreate()
        savedStateController.performRestore(null)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // LifecycleService dispatches service lifecycle events from this call.
        // ComposeView and SceneView depend on those events while hosted in the overlay.
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        // Do not enter foreground mode until the user-granted overlay capability
        // is present. This makes permission failures explicit rather than leaving
        // a foreground service that never displays the companion window.
        if (!android.provider.Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "امنح موهاي إذن الظهور فوق التطبيقات أولاً.", Toast.LENGTH_LONG).show()
            publishOverlayState(false)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        try {
            startAsForegroundService()
            showOverlay()
        } catch (failure: SecurityException) {
            Log.e("MohAIOverlay", "Android denied the companion foreground service", failure)
            Toast.makeText(
                this,
                "رفض Android تشغيل الروبوت. تحقق من أذونات خدمة foreground والظهور فوق التطبيقات.",
                Toast.LENGTH_LONG
            ).show()
            publishOverlayState(false)
            stopSelf(startId)
        } catch (failure: RuntimeException) {
            Log.e("MohAIOverlay", "Could not start or attach the companion overlay", failure)
            Toast.makeText(
                this,
                "تعذر تشغيل الروبوت العائم: ${failure.localizedMessage ?: "خطأ في النظام"}",
                Toast.LENGTH_LONG
            ).show()
            publishOverlayState(false)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    /**
     * Keep the user-started overlay alive after its launching Activity leaves
     * the foreground. The ongoing notification also gives the user a visible
     * system control for stopping the companion.
     */
    private fun startAsForegroundService() {
        val notificationManager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notificationManager.createNotificationChannel(
                NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    "الروبوت العائم",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "إشعار تشغيل الروبوت العائم في MohAI"
                }
            )
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, CompanionOverlayService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("موهاي يعمل")
            .setContentText("الروبوت العائم نشط. يمكنك إيقافه من هنا.")
            .setContentIntent(openAppIntent)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "إيقاف الروبوت",
                stopIntent
            )
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun showOverlay() {
        if (!android.provider.Settings.canDrawOverlays(this) || overlayView != null) {
            if (!android.provider.Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "يحتاج موهاي إلى إذن الظهور فوق التطبيقات.", Toast.LENGTH_LONG).show()
                stopSelf()
            }
            return
        }

        val container = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(Color.rgb(18, 26, 42))
                setStroke(dp(1), Color.rgb(105, 170, 255))
            }
            clipToOutline = true
        }

        // WindowManager creates an independent View tree. A LifecycleService
        // supplies only LifecycleOwner, so explicitly provide the SavedState and
        // ViewModel owners ComposeView expects as well, before attaching the root.
        container.setViewTreeLifecycleOwner(overlayLifecycleOwner)
        container.setViewTreeSavedStateRegistryOwner(this@CompanionOverlayService)
        container.setViewTreeViewModelStoreOwner(this@CompanionOverlayService)

        val companionView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(overlayLifecycleOwner)
            setViewTreeSavedStateRegistryOwner(this@CompanionOverlayService)
            setViewTreeViewModelStoreOwner(this@CompanionOverlayService)
            setContent { FloatingCompanion3DContent() }
        }
        container.addView(
            companionView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        val dragHandle = TextView(this).apply {
            text = "⠿"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            contentDescription = "اسحب لنقل الروبوت العائم"
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.rgb(32, 42, 61))
            }
        }
        val close = TextView(this).apply {
            text = "×"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            contentDescription = "إغلاق الروبوت العائم"
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.rgb(32, 42, 61))
            }
            setOnClickListener { stopSelf() }
        }
        container.addView(
            dragHandle,
            FrameLayout.LayoutParams(dp(34), dp(34), Gravity.TOP or Gravity.START).apply {
                leftMargin = dp(5)
                topMargin = dp(5)
            }
        )
        container.addView(
            close,
            FrameLayout.LayoutParams(dp(34), dp(34), Gravity.TOP or Gravity.END).apply {
                rightMargin = dp(5)
                topMargin = dp(5)
            }
        )

        val params = WindowManager.LayoutParams(
            dp(280),
            dp(420),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(18)
            y = dp(180)
        }

        dragHandle.setOnTouchListener(DragTouchListener(params))
        try {
            windowManager.addView(container, params)
            overlayLifecycleOwner.moveToResumed()
            overlayView = container
            overlayParams = params
            publishOverlayState(true)
        } catch (_: SecurityException) {
            Toast.makeText(this, "تعذر عرض موهاي. تحقق من إذن الظهور فوق التطبيقات.", Toast.LENGTH_LONG).show()
            stopSelf()
        } catch (_: WindowManager.BadTokenException) {
            stopSelf()
        }
    }

    private inner class DragTouchListener(
        private val params: WindowManager.LayoutParams
    ) : View.OnTouchListener {
        private var startRawX = 0f
        private var startRawY = 0f
        private var startX = 0
        private var startY = 0
        private var moved = false

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startRawX = event.rawX
                    startRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    moved = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startRawX
                    val dy = event.rawY - startRawY
                    if (abs(dx) > dp(4) || abs(dy) > dp(4)) moved = true
                    val currentOverlay = overlayView ?: return true
                    // Use the physical display bounds rather than app-window metrics so the
                    // overlay remains draggable across the full screen, including system areas.
                    // Read them during the gesture to adapt after display rotation or resizing.
                    val displayMetrics = DisplayMetrics()
                    @Suppress("DEPRECATION")
                    windowManager.defaultDisplay.getRealMetrics(displayMetrics)
                    val maxX = (displayMetrics.widthPixels - currentOverlay.width).coerceAtLeast(0)
                    val maxY = (displayMetrics.heightPixels - currentOverlay.height).coerceAtLeast(0)
                    params.x = (startX + dx.toInt()).coerceIn(0, maxX)
                    params.y = (startY + dy.toInt()).coerceIn(0, maxY)
                    try {
                        windowManager.updateViewLayout(currentOverlay, params)
                    } catch (_: RuntimeException) {
                        // Permission revocation or system window removal must stop the
                        // service cleanly instead of crashing the application process.
                        stopSelf()
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) view.performClick()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    moved = false
                    return true
                }
            }
            return false
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        overlayLifecycleOwner.moveToDestroyed()
        overlayView?.let { view ->
            try {
                windowManager.removeView(view)
            } catch (_: RuntimeException) {
                // The system may already have removed the window or its permission.
            }
        }
        overlayView = null
        overlayParams = null
        publishOverlayState(false)
        overlayViewModelStore.clear()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun publishOverlayState(running: Boolean) {
        // SharedPreferences can outlive a force-stopped process. Keep a process-local
        // liveness bit as the first gate so a stale persisted "true" is never reported
        // after Android recreates the app process.
        overlayActiveInThisProcess = running
        getSharedPreferences(OVERLAY_PREFS, MODE_PRIVATE).edit()
            .putBoolean(OVERLAY_RUNNING, running)
            .apply()
        sendBroadcast(
            Intent(ACTION_STATE)
                .setPackage(packageName)
                .putExtra(EXTRA_RUNNING, running)
        )
    }

    companion object {
        const val ACTION_STOP = "com.mohai.app.action.STOP_COMPANION_OVERLAY"
        const val ACTION_STATE = "com.mohai.app.action.COMPANION_OVERLAY_STATE"
        const val EXTRA_RUNNING = "running"
        private const val OVERLAY_PREFS = "mohai_overlay_state"
        private const val OVERLAY_RUNNING = "running"
        private const val NOTIFICATION_CHANNEL_ID = "mohai_companion_overlay"
        private const val NOTIFICATION_ID = 4101

        @Volatile
        private var overlayActiveInThisProcess: Boolean = false

        fun isRunning(context: android.content.Context): Boolean =
            overlayActiveInThisProcess &&
                context.getSharedPreferences(OVERLAY_PREFS, android.content.Context.MODE_PRIVATE)
                    .getBoolean(OVERLAY_RUNNING, false)
    }
}