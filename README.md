<div align="center">

# Weverse DM Translator

**面向 Android 的 Weverse DM 实时韩中翻译工具**

无障碍文本读取 · 跨气泡上下文理解 · 原气泡覆盖渲染

[![Release](https://img.shields.io/github/v/release/Tracywu1/weverse-translator?style=flat-square&label=version)](https://github.com/Tracywu1/weverse-translator/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#快速开始)
[![Kotlin](https://img.shields.io/badge/Kotlin-Zero%20Deps-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](#更多信息)
[![License](https://img.shields.io/github/license/Tracywu1/weverse-translator?style=flat-square)](LICENSE)

**简体中文** · [English](README.en.md)

</div>

> **免责声明**：非官方个人工具项目，与 Weverse、HYBE、OpenAI 均无隶属、赞助或官方合作关系。

---

## 快速开始

### ⬇ 下载安装包

- **最新版本**：[**WeverseTranslator v0.5.6 APK**](https://github.com/Tracywu1/weverse-translator/releases/download/v0.5.6/WeverseTranslator-v0.5.6.apk)
- **历史版本**：[GitHub Releases](https://github.com/Tracywu1/weverse-translator/releases)

### 上手步骤

1. **安装并配置引擎**：打开应用，二选一完成配置：
   - **ChatGPT 套餐**：点击 **Continue with ChatGPT** 完成 Plus / Pro 授权（无需 API Key）。
   - **Gemini API**：点击切换引擎到 **Gemini API**，从 [Google AI Studio](https://aistudio.google.com/apikey) 复制免费 API Key 后点击 **「一键粘贴并保存」**。
2. **开启无障碍**：点击「打开无障碍设置」，启用 **Weverse DM 翻译** 服务。
3. **开始使用**：返回应用确认状态均为 `✓`，打开 Weverse 进入 DM 对话即可自动翻译。
4. **随时开关**：可在应用首页切换「实时翻译」，或在 Android 下拉快捷设置面板添加 **「Weverse 翻译」** 磁贴一键暂停/恢复。

> **升级提示**：Android 卸载应用会清空无障碍授权与本机登录态；若从不同签名版本覆盖失败需要卸载重装，重装后重新授权一次即可。

---

## 核心特性

### 1. 针对偶像 DM 优化的语境翻译
- **跨气泡语义拼接**：艺人常把一句话拆成 2～3 条短气泡发送，工具会先合并理解语义再按原气泡数量拆回中文，并在后续气泡到达时自动重译最近短句。
- **玩词与粉圈梗重建**：结合当前艺人名（支持韩文及英文/数字艺名）与前后关键词识别谐音、字形替换、合成词和角色设定；能在中文里重现的优先重现，否则给极短中文括注。
- **纯艺人侧上下文 & 保守人名**：仅使用艺人侧连续韩文作为上下文，排除用户回复；缺少明确人物依据时不擅自把普通词译成人名。
- **双引擎自由切换**：同时支持 **ChatGPT Plus / Pro 套餐**（优先 Sol 模型）和 **Google Gemini API Key**（自动优选可用 Flash 模型），失败时自动分级退避，避免无效刷接口。

### 2. 原位覆盖阅读体验
- **原气泡对齐渲染**：通过单容器悬浮窗将译文直接盖在对应艺人气泡位置，滚动跟手，无遮挡底部字幕条。
- **深浅色模式自适应**：自动跟随系统浅色 / 深色主题切换气泡配色。
- **精准过滤噪音**：自动跳过顶部标题、发送者昵称、右对齐用户消息、韩文时间戳/日期分隔条以及底部输入框内容。

### 3. 轻量、省电与隐私边界
- **零截屏、零 OCR**：仅通过 Android `AccessibilityService` 读取可见文本节点，且严格限定包名 `co.benx.weverse`。
- **按需休眠 & 分层缓存**：离开 Weverse 自动隐藏并停止轮询；较长译文按艺人隔离异步缓存于本机，短句不跨重启复用。
- **极简架构**：纯 Android 原生 API 与 Kotlin 实现，无第三方依赖、无自建后端服务器。

---

## 翻译策略示例

| 场景 | 原文特征 | 处理方式 |
| :--- | :--- | :--- |
| **跨气泡拆句** | `근데 내여자야` + `졸릴때 잠깨는법 좀` | 先整体理解再拆回：`但是，我的女孩呀，` / `困的时候有没有什么醒困的方法？` |
| **玩词 / 造词** | 艺人名含 `명`，附近出现 `코알라` → `띵알라` | 结合艺人名与上下文保留梗关系（如译作 `明考拉`），不机械音译 |
| **多义词 / 人名** | 如 `수정` 等既像姓名又像普通词的形式 | 优先按句法与当前话题理解，避免凭空脑补具体人名 |
| **语气与角色梗** | `ㅋㅋ`、`ㅎㅎ`、`ㅠㅠ`、猫/狗设定、撒娇称呼 | 尽量还原原有亲密感与语气，不自行添油加醋 |

---

## 工作原理与隐私说明

```text
Weverse DM 可见节点 (co.benx.weverse)
  └─▶ 过滤 UI / 昵称 / 时间 / 用户消息 / 输入框
        └─▶ 提取艺人名 + 最近 2~3 条跨气泡拼接 + 艺人侧上下文
              └─▶ ChatGPT OAuth (PKCE) 或 Gemini API (AI Studio Key)
                    └─▶ 分层本地缓存 (按艺人隔离) ──▶ 单容器原气泡覆盖渲染
```

| 数据项 | 去向与处理方式 |
| :--- | :--- |
| **发送到 AI 服务** | 仅当前待翻译的艺人侧韩文、聊天对象名称及最近艺人侧韩文上下文，仅发往你当前选中的引擎（OpenAI `store: false` 或 Google Gemini） |
| **绝不采集 / 不发送** | 不截屏、不做 OCR、不读取其他 App、不发送右侧用户回复 |
| **仅保存在本机** | ChatGPT OAuth 凭据 / Gemini API Key（应用私有存储，`allowBackup="false"`）与较长句子的本地译文缓存 |
| **第三方服务器** | 无自建云端数据库或中转翻译服务，流量直连 OpenAI / Google 官方接口 |

> Android 无障碍权限能力较强，安装第三方 APK 前建议先核对源码与 Release 来源。

---

## 更多信息

<details>
<summary><b>项目结构</b></summary>

```text
.
├── app/src/main/
│   ├── java/com/cc/weversetranslator/
│   │   ├── AppPrefs.kt                    # 本地设置与凭据存储
│   │   ├── MainActivity.kt                # 登录授权、状态页与测试翻译
│   │   ├── OpenAiAuth.kt                  # ChatGPT OAuth2 PKCE + JWKS 验签与续期
│   │   ├── OverlayController.kt           # 单容器原气泡 Overlay 与深色模式渲染
│   │   ├── TranslationCache.kt            # 按艺人隔离的异步批量本地缓存
│   │   ├── TranslationClient.kt           # Responses API 流式请求与 Prompt 策略
│   │   ├── TranslationTileService.kt      # Android 下拉状态栏快捷开关
│   │   └── WeverseAccessibilityService.kt # 无障碍节点提取、过滤、拼接与调度
│   ├── res/
│   └── AndroidManifest.xml
├── .github/workflows/                     # 自动构建 APK 与版本发布 CI
├── LICENSE
└── README*.md
```

</details>

<details>
<summary><b>当前限制与后续计划</b></summary>

**当前限制**
- 依赖 Weverse 页面暴露的无障碍文本节点，无文本节点的消息会被跳过。
- 超长中文译文会自动缩小字号以适配原气泡尺寸。
- 极短且强依赖缺失上下文的句子、最新粉圈梗仍可能存在歧义。
- 目前仅针对「韩文 → 简体中文」优化；开发阶段使用 Debug 签名。

**后续计划**
- 配置固定 Release 签名密钥，方便无缝覆盖升级。
- 支持更多目标语言。

</details>

<details>
<summary><b>版本更新记录（v0.4.0 – v0.5.6）</b></summary>

- **v0.5.6**：新增 Google Gemini API Key 翻译引擎（AI Studio 一键粘贴、自动优选 Flash 模型、首页随时在 ChatGPT / Gemini 间切换）。
- **v0.5.5**：修复切换艺人请求竞态、非韩文艺人名识别、右侧用户韩文消息过滤与 OAuth 并发刷新问题；新增失败退避、单容器深色模式 Overlay、后台批量落盘缓存、按需省电轮询与下拉快捷开关；补充 MIT 协议。
- **v0.5.4**：加入跨气泡语义拼接、最近气泡重译、艺人名辅助玩词识别与按艺人隔离缓存。
- **v0.5.3**：上下文限定为艺人侧韩文，保守人名判断，并使旧版本错误缓存失效。
- **v0.5.2**：移除 Weverse 内「译 / 原」浮钮与单气泡切换，精简交互。
- **v0.5.1**：彻底移除 OCR 和截屏链路。
- **v0.5.0**：引入上下文翻译、本地持久缓存与交互优化。
- **v0.4.0**：从底部面板/独立卡片升级为原气泡区域内嵌 Overlay。

</details>

---

## 许可与声明

- 本项目基于 [MIT License](LICENSE) 开源。
- Weverse DM 内容可能受 Weverse 平台条款约束，请用户自行负责相关内容的访问、处理与使用方式。
