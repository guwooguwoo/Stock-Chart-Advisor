package com.my.stockai

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

/**
 * 사용자가 AI 엔진(Groq/Gemini)을 선택하고, API 키를 암호화 저장하며, 오버레이를 켜고 끄는 메인 설정 화면
 */
class MainActivity : AppCompatActivity() {

    private lateinit var apiKeyManager: ApiKeyManager
    private lateinit var groqKeyInput: EditText
    private lateinit var geminiKeyInput: EditText
    private lateinit var providerRadioGroup: RadioGroup
    private lateinit var radioGroq: RadioButton
    private lateinit var radioGemini: RadioButton

    // 화면 캡처(MediaProjection) 권한 요청 런처
    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val serviceIntent = Intent(this, OverlayService::class.java).apply {
                putExtra("RESULT_CODE", result.resultCode)
                putExtra("DATA", result.data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            Toast.makeText(this, "플로팅 버튼이 실행되었습니다! 증권사 앱을 열어보세요.", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "화면 캡처 권한이 거부되었습니다.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        apiKeyManager = ApiKeyManager(this)

        // XML 파일 없이도 바로 빌드되도록 코드 기반 깔끔한 UI 구성
        val scrollView = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0D1117"))
        }

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 72, 56, 72)
        }

        val titleText = TextView(this).apply {
            text = "📈 AI 주식 차트 어드바이저"
            textSize = 24f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, 16)
        }

        val subTitleText = TextView(this).apply {
            text = "사용할 AI 엔진을 선택하고 개인 API 키를 안전하게 저장하세요. 키는 기기 내부에만 암호화되어 보관됩니다."
            textSize = 14f
            setTextColor(Color.parseColor("#8B949E"))
            setPadding(0, 0, 0, 48)
        }

        // 1. AI 엔진 선택 라디오 그룹
        val engineLabel = TextView(this).apply {
            text = "1. 분석 AI 엔진 선택"
            textSize = 16f
            setTextColor(Color.parseColor("#58A6FF"))
            setPadding(0, 0, 0, 16)
        }

        radioGroq = RadioButton(this).apply {
            text = "⚡ Groq AI (추천 - 0.5초 초고속 분석)"
            setTextColor(Color.WHITE)
            textSize = 15f
        }

        radioGemini = RadioButton(this).apply {
            text = "🧠 Google Gemini (정밀 차트 패턴 분석)"
            setTextColor(Color.WHITE)
            textSize = 15f
        }

        providerRadioGroup = RadioGroup(this).apply {
            addView(radioGroq)
            addView(radioGemini)
            setPadding(0, 0, 0, 40)
        }

        // 저장된 선택 상태 복원
        when (apiKeyManager.getSelectedProvider()) {
            AiProvider.GROQ -> radioGroq.isChecked = true
            AiProvider.GEMINI -> radioGemini.isChecked = true
        }

        // 2. Groq API 키 입력칸
        val groqLabel = TextView(this).apply {
            text = "2. Groq API Key (gsk_...)"
            textSize = 14f
            setTextColor(Color.parseColor("#C9D1D9"))
        }

        groqKeyInput = EditText(this).apply {
            hint = "Groq API 키를 붙여넣으세요"
            setHintTextColor(Color.parseColor("#484F58"))
            setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(apiKeyManager.getApiKey(AiProvider.GROQ))
        }

        // 3. Gemini API 키 입력칸
        val geminiLabel = TextView(this).apply {
            text = "3. Gemini API Key (AIza...)"
            textSize = 14f
            setTextColor(Color.parseColor("#C9D1D9"))
            setPadding(0, 24, 0, 0)
        }

        geminiKeyInput = EditText(this).apply {
            hint = "Gemini API 키를 붙여넣으세요"
            setHintTextColor(Color.parseColor("#484F58"))
            setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(apiKeyManager.getApiKey(AiProvider.GEMINI))
        }

        // 설정 저장 버튼
        val saveButton = Button(this).apply {
            text = "💾 설정 및 API 키 암호화 저장"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#238636"))
            setOnClickListener {
                saveSettings()
            }
        }

        // 오버레이 시작 버튼
        val startOverlayButton = Button(this).apply {
            text = "🚀 차트 분석 플로팅 버튼 켜기"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1F6FEB"))
            setOnClickListener {
                saveSettings()
                checkPermissionsAndStartOverlay()
            }
        }

        // 오버레이 종료 버튼
        val stopOverlayButton = Button(this).apply {
            text = "🛑 플로팅 버튼 끄기"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#DA3633"))
            setOnClickListener {
                val stopIntent = Intent(this@MainActivity, OverlayService::class.java).apply {
                    action = "STOP_SERVICE"
                }
                startService(stopIntent)
                Toast.makeText(this@MainActivity, "플로팅 버튼이 종료되었습니다.", Toast.LENGTH_SHORT).show()
            }
        }

        val btnMargin = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = 32
        }

        rootLayout.addView(titleText)
        rootLayout.addView(subTitleText)
        rootLayout.addView(engineLabel)
        rootLayout.addView(providerRadioGroup)
        rootLayout.addView(groqLabel)
        rootLayout.addView(groqKeyInput)
        rootLayout.addView(geminiLabel)
        rootLayout.addView(geminiKeyInput)
        rootLayout.addView(saveButton, btnMargin)
        rootLayout.addView(startOverlayButton, btnMargin)
        rootLayout.addView(stopOverlayButton, btnMargin)

        scrollView.addView(rootLayout)
        setContentView(scrollView)
    }

    private fun saveSettings() {
        val selected = if (radioGroq.isChecked) AiProvider.GROQ else AiProvider.GEMINI
        apiKeyManager.setSelectedProvider(selected)
        apiKeyManager.saveApiKey(AiProvider.GROQ, groqKeyInput.text.toString())
        apiKeyManager.saveApiKey(AiProvider.GEMINI, geminiKeyInput.text.toString())
        Toast.makeText(this, "설정이 안전하게 암호화 저장되었습니다 (${selected.name})", Toast.LENGTH_SHORT).show()
    }

    private fun checkPermissionsAndStartOverlay() {
        // 1. 다른 앱 위에 표시 권한 확인
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "'다른 앱 위에 표시' 권한을 허용해 주세요.", Toast.LENGTH_LONG).show()
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
            return
        }

        // 2. 화면 캡처(MediaProjection) 시스템 팝업 요청
        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        screenCaptureLauncher.launch(projectionManager.createScreenCaptureIntent())
    }
}
