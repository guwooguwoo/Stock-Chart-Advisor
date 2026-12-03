package com.my.stockai

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 다른 앱 위에 플로팅 버튼을 띄우고, 클릭 시 화면을 캡처해 AI 분석 결과를 팝업으로 보여주는 서비스
 */
class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var floatingButtonView: View? = null
    private var resultPopupView: View? = null

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private var screenWidth = 1080
    private var screenHeight = 2400
    private var screenDensity = 420

    private lateinit var apiKeyManager: ApiKeyManager
    private val aiAnalyzer = ChartAiAnalyzer()
    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        apiKeyManager = ApiKeyManager(this)

        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        screenWidth = metrics.widthPixels
        screenHeight = metrics.heightPixels
        screenDensity = metrics.densityDpi

        startForegroundNotification()
        createFloatingButton()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP_SERVICE") {
            stopSelf()
            return START_NOT_STICKY
        }

        val resultCode = intent?.getIntExtra("RESULT_CODE", Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra("DATA", Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra("DATA")
        }

        if (resultCode == Activity.RESULT_OK && data != null) {
            val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjection = projectionManager.getMediaProjection(resultCode, data)
            setupVirtualDisplay()
        }

        return START_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "stock_ai_overlay_channel"
        val channel = NotificationChannel(
            channelId,
            "AI 차트 어드바이저 실행 중",
            NotificationManager.IMPORTANCE_LOW
        )
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("AI 차트 어드바이저 활성화됨")
            .setContentText("증권사 앱에서 플로팅 버튼을 눌러 차트를 분석하세요.")
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .build()

        startForeground(1001, notification)
    }

    private fun setupVirtualDisplay() {
        imageReader = ImageReader.newInstance(screenWidth, screenHeight, PixelFormat.RGBA_8888, 2)
        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "StockChartCapture",
            screenWidth,
            screenHeight,
            screenDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface,
            null,
            null
        )
    }

    /**
     * 화면 위에 떠다니는 드래그 가능한 'AI 분석' 버튼 생성
     */
    private fun createFloatingButton() {
        val button = TextView(this).apply {
            text = "📈 AI\n분석"
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(28, 28, 28, 28)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E61E88E5")) // 세련된 반투명 블루
                setStroke(4, Color.WHITE)
            }
            elevation = 12f
        }

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenWidth - 220
            y = screenHeight / 3
        }

        // 드래그 이동 및 클릭 이벤트 처리
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        button.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(button, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val diffX = Math.abs(event.rawX - initialTouchX)
                    val diffY = Math.abs(event.rawY - initialTouchY)
                    // 10px 이하 움직임이면 '클릭'으로 간주하여 차트 분석 실행
                    if (diffX < 10 && diffY < 10) {
                        captureAndAnalyze()
                    }
                    true
                }
                else -> false
            }
        }

        floatingButtonView = button
        windowManager.addView(button, params)
    }

    /**
     * 현재 화면을 순간 캡처하여 AI 분석 요청
     */
    private fun captureAndAnalyze() {
        val provider = apiKeyManager.getSelectedProvider()
        val apiKey = apiKeyManager.getApiKey(provider)

        showResultPopup("⏳ [${provider.name}] 차트 패턴 및 추세 분석 중...\n잠시만 기다려 주세요.")

        // 플로팅 버튼과 팝업이 차트를 가리지 않도록 잠시 숨긴 후 캡처
        floatingButtonView?.visibility = View.INVISIBLE
        resultPopupView?.visibility = View.INVISIBLE

        Handler(Looper.getMainLooper()).postDelayed({
            val bitmap = captureScreenBitmap()

            // 캡처 직후 UI 다시 표시
            floatingButtonView?.visibility = View.VISIBLE
            resultPopupView?.visibility = View.VISIBLE

            if (bitmap == null) {
                showResultPopup("❌ 화면 캡처에 실패했습니다.\n앱에서 오버레이를 껐다 다시 켜주세요.")
                return@postDelayed
            }

            serviceScope.launch {
                val analysisResult = aiAnalyzer.analyzeChart(bitmap, provider, apiKey)
                showResultPopup("🤖 [${provider.name} AI 차트 브리핑]\n\n$analysisResult")
            }
        }, 150)
    }

    private fun captureScreenBitmap(): Bitmap? {
        val image = imageReader?.acquireLatestImage() ?: return null
        return try {
            val planes = image.planes
            val buffer = planes[0].buffer
            val pixelStride = planes[0].pixelStride
            val rowStride = planes[0].rowStride
            val rowPadding = rowStride - pixelStride * screenWidth

            val bitmap = Bitmap.createBitmap(
                screenWidth + rowPadding / pixelStride,
                screenHeight,
                Bitmap.Config.ARGB_8888
            )
            bitmap.copyPixelsFromBuffer(buffer)
            Bitmap.createBitmap(bitmap, 0, 0, screenWidth, screenHeight)
        } catch (e: Exception) {
            null
        } finally {
            image.close()
        }
    }

    /**
     * 차트 위에 반투명 카드 형태로 AI 분석 결과를 띄우는 팝업
     */
    private fun showResultPopup(message: String) {
        removeResultPopup()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 36, 44, 36)
            background = GradientDrawable().apply {
                cornerRadius = 36f
                setColor(Color.parseColor("#F2161B22")) // 다크 모드 반투명 카드 배경
                setStroke(3, Color.parseColor("#58A6FF"))
            }
            elevation = 20f
        }

        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                550 // 팝업 최대 높이 제한 (차트를 너무 많이 가리지 않도록)
            )
        }

        val textView = TextView(this).apply {
            text = message
            textSize = 14f
            setTextColor(Color.WHITE)
            setLineSpacing(8f, 1.1f)
        }
        scrollView.addView(textView)

        val closeBtn = Button(this).apply {
            text = "닫기 ✕"
            textSize = 13f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#30363D"))
            setOnClickListener { removeResultPopup() }
        }

        val btnParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = 24
        }

        container.addView(scrollView)
        container.addView(closeBtn, btnParams)

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            (screenWidth * 0.90).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = 140
        }

        resultPopupView = container
        windowManager.addView(container, params)
    }

    private fun removeResultPopup() {
        resultPopupView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {}
            resultPopupView = null
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        floatingButtonView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {}
        }
        removeResultPopup()
        virtualDisplay?.release()
        imageReader?.close()
        mediaProjection?.stop()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
