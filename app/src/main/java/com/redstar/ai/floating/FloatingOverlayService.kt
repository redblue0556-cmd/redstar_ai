package com.redstar.ai.floating

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.redstar.ai.MainActivity
import com.redstar.ai.R
import com.redstar.ai.ai.RedStarAiEngine
import com.redstar.ai.core.util.ErrorMapper
import com.redstar.ai.domain.model.AssistantMode
import com.redstar.ai.domain.model.ModelCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Official SYSTEM_ALERT_WINDOW Floating AI Assistant Overlay.
 * Features: draggable RedStar bubble, expandable dark glassmorphic mini chat panel,
 * quick prompts, live Firebase AI Logic responses, copy button, open full Vision/app, minimize, close.
 */
class FloatingOverlayService : Service() {

    companion object {
        private const val CHANNEL_ID = "redstar_overlay"
        private const val NOTIF_ID = 4201
        var isRunning: Boolean = false
            private set

        fun start(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, FloatingOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            return true
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingOverlayService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val aiEngine = RedStarAiEngine()

    private lateinit var wm: WindowManager
    private var rootView: View? = null
    private var bubbleView: View? = null
    private var panelView: View? = null
    private var lp: WindowManager.LayoutParams? = null
    private var expanded = false
    private var lastResponse = ""

    private fun dp(v: Float): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics
    ).toInt()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        isRunning = true
        wm = getSystemService(WindowManager::class.java)
        startOverlayForeground()
        buildOverlay()
    }

    private fun startOverlayForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.fgs_overlay_channel),
            NotificationManager.IMPORTANCE_LOW
        )
        nm.createNotificationChannel(channel)
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("RedStar AI Aktif")
            .setContentText("Ketuk bubble merah mengambang untuk bantuan cepat.")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun buildOverlay() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Bubble view
        val bubble = ImageView(this).apply {
            setImageResource(R.drawable.ic_redstar_logo_1798178073775)
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#CC140C18"))
                setStroke(dp(2f), Color.parseColor("#FFE11D48"))
            }
            clipToOutline = true
            elevation = dp(8f).toFloat()
            layoutParams = LinearLayout.LayoutParams(dp(58f), dp(58f))
            contentDescription = "RedStar AI Floating Bubble"
        }

        // Expanded dark glassmorphic panel
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
            background = GradientDrawable().apply {
                cornerRadius = dp(22f).toFloat()
                setColor(Color.parseColor("#EC0C0910"))
                setStroke(dp(1.2f), Color.parseColor("#88E11D48"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(308f), LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "RedStar AI"
            setTextColor(Color.WHITE)
            textSize = 15f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnMin = makeActionChip("—") { toggleExpanded(false) }
        val btnClose = makeActionChip("✕") { stopSelf() }
        header.addView(title)
        header.addView(btnMin)
        header.addView(btnClose)
        panel.addView(header)

        val responseView = TextView(this).apply {
            text = "Siap membantu! Ketik pertanyaan atau pilih prompt cepat di bawah."
            setTextColor(Color.parseColor("#EAE6F2"))
            textSize = 13f
            setPadding(dp(4f), dp(8f), dp(4f), dp(8f))
        }
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(165f)
            ).apply { topMargin = dp(8f) }
            addView(responseView)
        }
        panel.addView(scroll)

        val input = EditText(this).apply {
            hint = "Tanya cepat…"
            setHintTextColor(Color.parseColor("#908A9D"))
            setTextColor(Color.WHITE)
            textSize = 13.5f
            background = GradientDrawable().apply {
                cornerRadius = dp(14f).toFloat()
                setColor(Color.parseColor("#FF191322"))
                setStroke(dp(1f), Color.parseColor("#44FFFFFF"))
            }
            setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8f) }
        }
        panel.addView(input)

        val askAi: (String) -> Unit = { q ->
            if (q.isNotBlank()) {
                responseView.text = "Berpikir…"
                scope.launch {
                    try {
                        val reply = aiEngine.generateOnce(
                            modelId = ModelCatalog.FALLBACK_MODEL_ID,
                            mode = AssistantMode.CHAT,
                            prompt = q
                        )
                        lastResponse = reply
                        responseView.text = reply
                        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                    } catch (e: Exception) {
                        responseView.text = ErrorMapper.toUserMessage(e)
                    }
                }
            }
        }

        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6f) }
        }
        quickRow.addView(makeQuickBtn("Ringkas") { askAi("Beri saya 3 tips belajar efektif hari ini.") })
        quickRow.addView(makeQuickBtn("Screen") {
            startActivity(Intent(this@FloatingOverlayService, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra("open_route", "vision")
            })
            toggleExpanded(false)
        })
        quickRow.addView(makeQuickBtn("Salin") {
            if (lastResponse.isNotBlank()) {
                val cm = getSystemService(ClipboardManager::class.java)
                cm.setPrimaryClip(ClipData.newPlainText("RedStar AI", lastResponse))
                Toast.makeText(this@FloatingOverlayService, "Respons disalin", Toast.LENGTH_SHORT).show()
            }
        })
        panel.addView(quickRow)

        val sendBtn = Button(this).apply {
            text = "Kirim ke RedStar AI"
            setTextColor(Color.WHITE)
            isAllCaps = false
            background = GradientDrawable().apply {
                cornerRadius = dp(14f).toFloat()
                setColor(Color.parseColor("#FFE11D48"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42f)
            ).apply { topMargin = dp(8f) }
            setOnClickListener {
                val q = input.text.toString().trim()
                input.setText("")
                askAi(q)
            }
        }
        panel.addView(sendBtn)

        container.addView(bubble)
        container.addView(panel)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16f)
            y = dp(160f)
        }

        attachDragListener(bubble, params) { toggleExpanded(true) }
        attachDragListener(header, params, null)

        rootView = container
        bubbleView = bubble
        panelView = panel
        lp = params
        wm.addView(container, params)
    }

    private fun makeActionChip(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 15f
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(dp(40f), dp(36f))
        setOnClickListener { onClick() }
    }

    private fun makeQuickBtn(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(Color.parseColor("#FFD9E2"))
        textSize = 12f
        gravity = Gravity.CENTER
        setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
        background = GradientDrawable().apply {
            cornerRadius = dp(10f).toFloat()
            setColor(Color.parseColor("#33E11D48"))
        }
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(4f)
        }
        setOnClickListener { onClick() }
    }

    private fun toggleExpanded(expand: Boolean) {
        expanded = expand
        bubbleView?.visibility = if (expand) View.GONE else View.VISIBLE
        panelView?.visibility = if (expand) View.VISIBLE else View.GONE
        val params = lp ?: return
        params.flags = if (expand) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        runCatching { wm.updateViewLayout(rootView, params) }
    }

    private fun attachDragListener(target: View, params: WindowManager.LayoutParams, onTap: (() -> Unit)?) {
        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        target.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x; initY = params.y
                    touchX = event.rawX; touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (kotlin.math.abs(dx) > 10 || kotlin.math.abs(dy) > 10) moved = true
                    params.x = initX + dx
                    params.y = initY + dy
                    runCatching { wm.updateViewLayout(rootView, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) onTap?.invoke()
                    true
                }
                else -> false
            }
        }
    }

    override fun onDestroy() {
        isRunning = false
        scope.cancel()
        rootView?.let { runCatching { wm.removeView(it) } }
        rootView = null
        super.onDestroy()
    }
}
