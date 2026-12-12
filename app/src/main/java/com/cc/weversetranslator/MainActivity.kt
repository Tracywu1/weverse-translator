package com.cc.weversetranslator

import android.app.Activity
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.Executors

class MainActivity : Activity() {
    companion object {
        private const val AI_STUDIO_KEY_URL = "https://aistudio.google.com/apikey"
    }

    private val loginExecutor = Executors.newCachedThreadPool()
    private val testExecutor = Executors.newSingleThreadExecutor()
    @Volatile
    private var activeLoginFlow: OpenAiAuth.BrowserFlow? = null

    private lateinit var status: TextView
    private lateinit var switchProviderButton: Button
    private lateinit var sectionChatGpt: LinearLayout
    private lateinit var sectionGemini: LinearLayout
    private lateinit var loginButton: Button
    private lateinit var editGeminiKey: EditText
    private lateinit var translationToggleButton: Button
    private lateinit var disconnectButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        status = findViewById(R.id.textStatus)
        switchProviderButton = findViewById(R.id.buttonSwitchProvider)
        sectionChatGpt = findViewById(R.id.sectionChatGpt)
        sectionGemini = findViewById(R.id.sectionGemini)
        loginButton = findViewById(R.id.buttonLogin)
        editGeminiKey = findViewById(R.id.editGeminiKey)
        translationToggleButton = findViewById(R.id.buttonToggleTranslation)
        disconnectButton = findViewById(R.id.buttonDisconnect)

        switchProviderButton.setOnClickListener {
            val next = if (AppPrefs.isGeminiSelected(this)) {
                AppPrefs.PROVIDER_CHATGPT
            } else {
                AppPrefs.PROVIDER_GEMINI
            }
            AppPrefs.setProvider(this, next)
            refreshUi()
        }

        loginButton.setOnClickListener { startChatGptLogin() }
        findViewById<Button>(R.id.buttonPasteGeminiKey).setOnClickListener { pasteAndSaveGeminiKey() }
        findViewById<Button>(R.id.buttonSaveGeminiKey).setOnClickListener { saveGeminiKeyFromInput() }
        findViewById<Button>(R.id.buttonGetGeminiKey).setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AI_STUDIO_KEY_URL)))
        }

        translationToggleButton.setOnClickListener {
            AppPrefs.setTranslationEnabled(this, !AppPrefs.translationEnabled(this))
            TranslationTileService.requestUpdate(this)
            refreshUi()
        }

        findViewById<Button>(R.id.buttonTest).setOnClickListener { testTranslation() }
        disconnectButton.setOnClickListener {
            if (AppPrefs.isGeminiSelected(this)) {
                AppPrefs.clearGeminiCredentials(this)
                editGeminiKey.setText("")
                updateStatus("已清除本机 Gemini API Key")
            } else {
                AppPrefs.clearCredentials(this)
                updateStatus("已清除本机 ChatGPT 登录凭据")
            }
            refreshUi(keepMessage = true)
        }
        findViewById<Button>(R.id.buttonAccessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<Button>(R.id.buttonOpenWeverse).setOnClickListener {
            val launch = packageManager.getLaunchIntentForPackage("co.benx.weverse")
            if (launch != null) startActivity(launch) else updateStatus("设备上未找到 Weverse")
        }

        refreshUi()
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
    }

    override fun onDestroy() {
        activeLoginFlow?.cancel()
        activeLoginFlow = null
        loginExecutor.shutdownNow()
        testExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun pasteAndSaveGeminiKey() {
        val clipboard = getSystemService(ClipboardManager::class.java)
        val clip = clipboard?.primaryClip
        val raw = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0).coerceToText(this)?.toString().orEmpty()
        } else {
            ""
        }
        val cleaned = raw.trim()
        if (cleaned.isBlank()) {
            updateStatus("剪贴板为空，请先复制 Google AI Studio API Key")
            return
        }
        editGeminiKey.setText(cleaned)
        applyGeminiApiKey(cleaned)
    }

    private fun saveGeminiKeyFromInput() {
        val cleaned = editGeminiKey.text?.toString()?.trim().orEmpty()
        if (cleaned.isBlank()) {
            updateStatus("请先输入或粘贴 Gemini API Key")
            return
        }
        applyGeminiApiKey(cleaned)
    }

    private fun applyGeminiApiKey(apiKey: String) {
        AppPrefs.saveGeminiApiKey(this, apiKey)
        AppPrefs.setProvider(this, AppPrefs.PROVIDER_GEMINI)
        editGeminiKey.setText("")
        updateStatus("已保存 Gemini API Key（${maskKey(apiKey)}），可点击「测试当前引擎翻译」验证")
        refreshUi(keepMessage = true)
    }

    private fun startChatGptLogin() {
        activeLoginFlow?.cancel()
        activeLoginFlow = null
        updateStatus("正在准备 ChatGPT 登录…")
        loginExecutor.execute {
            var currentFlow: OpenAiAuth.BrowserFlow? = null
            val result = runCatching {
                val flow = OpenAiAuth(this).prepareBrowserFlow()
                currentFlow = flow
                activeLoginFlow = flow
                runOnUiThread {
                    if (activeLoginFlow !== flow) return@runOnUiThread
                    updateStatus("请在浏览器完成 ChatGPT 登录和套餐授权")
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(flow.url)))
                }
                flow.waitAndFinish()
            }
            runOnUiThread {
                val flow = currentFlow
                if (flow != null && activeLoginFlow !== flow) return@runOnUiThread
                activeLoginFlow = null
                result.onSuccess {
                    AppPrefs.clearModel(this)
                    AppPrefs.setProvider(this, AppPrefs.PROVIDER_CHATGPT)
                    refreshUi()
                }.onFailure { updateStatus("登录失败：${it.message ?: it.javaClass.simpleName}") }
            }
        }
    }

    private fun testTranslation() {
        val useGemini = AppPrefs.isGeminiSelected(this)
        if (!AppPrefs.isProviderReady(this)) {
            updateStatus(if (useGemini) "请先粘贴 Gemini API Key" else "请先使用 ChatGPT 登录")
            return
        }
        updateStatus(if (useGemini) "正在使用 Gemini API 测试翻译…" else "正在使用 ChatGPT 套餐测试翻译…")
        testExecutor.execute {
            val result = runCatching {
                TranslationClient(this).translate(
                    recentContext = listOf(
                        "애들이 난 강아지밖에 못하게 해",
                        "나도 다양한거 하고 싶어",
                        "아니 어울리는걸 떠나서"
                    ),
                    newMessages = listOf("이한이도 고양이를 시켜주는 마음도 있어")
                )
            }
            runOnUiThread {
                result.onSuccess {
                    val activeModel = if (useGemini) {
                        AppPrefs.geminiModelName(this).ifBlank { AppPrefs.geminiModel(this) }
                    } else {
                        AppPrefs.modelName(this).ifBlank { AppPrefs.model(this) }
                    }
                    val modelLine = if (activeModel.isNotBlank()) "（模型：$activeModel）\n" else "\n"
                    updateStatus("测试结果$modelLine$it")
                    refreshUi(keepMessage = true)
                }.onFailure { updateStatus("测试失败：${it.message ?: it.javaClass.simpleName}") }
            }
        }
    }

    private fun refreshUi(keepMessage: Boolean = false) {
        val useGemini = AppPrefs.isGeminiSelected(this)
        val chatGptConnected = AppPrefs.hasPlanAccess(this)
        val geminiConnected = AppPrefs.hasGeminiAccess(this)
        val accessibilityEnabled = isAccessibilityEnabled()
        val weverseInstalled = isWeverseInstalled()
        val translationEnabled = AppPrefs.translationEnabled(this)

        switchProviderButton.text = if (useGemini) {
            "当前引擎：Gemini API（点击切换到 ChatGPT）"
        } else {
            "当前引擎：ChatGPT 套餐（点击切换到 Gemini）"
        }
        sectionChatGpt.visibility = if (useGemini) View.GONE else View.VISIBLE
        sectionGemini.visibility = if (useGemini) View.VISIBLE else View.GONE
        loginButton.text = if (chatGptConnected) "重新授权 ChatGPT" else "Continue with ChatGPT"
        translationToggleButton.text = if (translationEnabled) "实时翻译：已开启" else "实时翻译：已暂停"
        disconnectButton.text = if (useGemini) "清除本机 Gemini API Key" else "清除本机 ChatGPT 登录"

        if (keepMessage) return

        status.text = buildString {
            append("当前引擎：").append(if (useGemini) "Gemini API" else "ChatGPT 套餐")
            if (useGemini) {
                val key = AppPrefs.geminiApiKey(this@MainActivity)
                val modelName = AppPrefs.geminiModelName(this@MainActivity)
                append("\nGemini：").append(if (geminiConnected) "✓ 已配置（${maskKey(key)}）" else "○ 待粘贴 API Key")
                if (modelName.isNotBlank()) append("\n模型：").append(modelName)
            } else {
                val email = AppPrefs.email(this@MainActivity)
                val modelName = AppPrefs.modelName(this@MainActivity)
                append("\nChatGPT：").append(if (chatGptConnected) "✓ 已连接" else "○ 待登录")
                if (email.isNotBlank()) append("\n账户：").append(email)
                if (modelName.isNotBlank()) append("\n模型：").append(modelName)
            }
            append("\n无障碍服务：").append(if (accessibilityEnabled) "✓ 已开启" else "○ 待开启")
            append("\nWeverse：").append(if (weverseInstalled) "✓ 已检测" else "○ 未检测")
            append("\n实时翻译：").append(if (translationEnabled) "✓ 开启" else "暂停")
        }
    }

    private fun maskKey(key: String): String {
        val trimmed = key.trim()
        if (trimmed.length <= 8) return "****"
        return "${trimmed.take(4)}…${trimmed.takeLast(4)}"
    }

    private fun isAccessibilityEnabled(): Boolean {
        val component = ComponentName(this, WeverseAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        return enabledServices.split(':').any { raw ->
            ComponentName.unflattenFromString(raw) == component
        }
    }

    private fun isWeverseInstalled(): Boolean = runCatching {
        packageManager.getApplicationInfo("co.benx.weverse", 0)
    }.isSuccess

    private fun updateStatus(message: String) {
        status.text = "状态：$message"
    }
}
