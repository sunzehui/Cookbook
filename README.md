# 饭总裁

**饭总裁** 是一个离线优先、无广告、无账号、无统计的原生 Android 菜谱本与厨房助手：收藏和整理菜谱、安排每周膳食、管理购物清单和食材库，并在做饭时提供分步指引、计时和语音朗读。菜谱、计划、清单和食材库完全离线可用；只有在你主动操作时才会联网（导入食谱链接、在线播放链接视频、检查更新、下载端侧翻译语言包）。

---

## 主要功能

### 菜谱本
- 结构化保存食材、步骤、备料/烹饪时间、基础份数、难度、厨师、场合、私房小贴士和营养数据
- 分类、自定义标签、关键词搜索，排序（最新、名称、最快、收藏）以及「随便看看」随机选菜
- 平板/大屏自动切换双栏布局；删除支持撤销；未保存修改有离开提醒

### 导入与翻译
- 粘贴或分享 **YouTube、Instagram、TikTok、Facebook、X、Pinterest** 链接或普通食谱网页，自动提取标题、作者、封面、时间、份数、食材、步骤和备注
- 可选端侧翻译（ML Kit，文字不出设备）：English / हिन्दी / मराठी / ગુજરાતી / தமிழ் / 简体中文，原文保留在备注里
- 支持从相册添加菜谱照片、上传本地视频，内置 Media3 ExoPlayer 播放与 YouTube / Instagram 内嵌播放

### AI 菜谱助手
- 可选功能：在设置里填入你自己的 AI 接口（OpenAI 兼容 API；内置 DeepSeek、通义千问、Kimi、智谱 GLM、硅基流动等国内服务的快捷预设）后，可以用自然语言描述菜谱，由 AI 按应用的结构化格式生成并导入；导入食谱时的翻译也可用 AI 完成（不依赖 Google 服务）
- 支持「食品柜拍照识别」：拍一张食材照片，AI 列出识别到的食材供勾选入库

### 烹饪模式
- 全屏分步指引、上一步/下一步、保持屏幕常亮
- 语音朗读步骤（系统 TTS，可选小米 MiMo TTS，需自备 API 密钥）
- 倒计时 / 秒表计时，后台到点通知
- 份量缩放与单位换算，只把缺少的食材送去购物清单
- 菜谱可导出为纯文本、Markdown、可打印 HTML 或带媒体的 `.zip` 菜谱包

### 膳食计划与桌面小组件
- 每周 7 天 × 早餐 / 午餐 / 加餐 / 晚餐，实时统计每日热量、蛋白质、碳水和脂肪
- 搜索选菜、复制某一天、「撤销」恢复清空的格子、一键分享单日或整周计划
- 桌面小组件显示今天的安排，跟随主题配色，点击直接打开食谱

### 购物清单
- 从食谱或整周膳食计划导入，自动跳过食材库里已有的常备食材
- 按来源分组，滑动移除带「撤销」，实时进度条，一键分享未购条目
- 勾选已购后自动同步到食材库；按词边界匹配食材库条目

### 食材库
- 记录常备食材、数量（可选）、是否有货、过期日期，到期前提醒
- **食材图片**：新建 / 编辑食材时可上传图片，列表显示缩略图
- **AI 批量导入**：把 AI 整理好的 JSON 粘贴进「批量导入」即可一次导入多个食材（格式见下）

### 主题、备份与语言
- 5 套香料主题（Kesar、Tulsi、Mitti、Masala、Haldi）× 浅色 / 深色 / 跟随系统
- 可移植的 ZIP（含照片与视频）或轻量 JSON 备份导出 / 恢复，可设置定期备份提醒
- 界面语言：English、हिन्दी、मराठी、ગુજરાતી、தமிழ்、简体中文

---

## 食材库批量导入格式

「批量导入」对话框里点「复制 AI 提示词」→ 发给任意 AI 并口述食材 → 把 AI 返回的 JSON 粘贴回来 → 点「导入」。

```json
{
  "items": [
    { "name": "鸡蛋", "quantity": "12 个", "expiryDate": "2027-01-20" },
    { "name": "生抽" }
  ]
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `name` | 是 | 食材名称 |
| `quantity` | 否 | 数量文字，不填默认为「有库存」 |
| `expiryDate` | 否 | 过期日期，`YYYY-MM-DD`（也接受 `/`、`.`、`年月日`）；也接受 `expiryDateMillis`（毫秒时间戳） |
| `available` | 否 | 是否有货，默认 `true`（也接受 `inStock`） |

- 也兼容顶层直接是数组 `[{...}, {...}]`、单个 `{ "name": ... }` 对象
- AI 回复里夹带的说明文字、```json 代码块会自动剥离
- 同名食材自动跳过；单次最多 500 条

---

## 技术栈

- Java 11，MVVM，Material 3
- Room 数据库（schema v10），Media3 ExoPlayer，Glide，ML Kit 翻译
- Android Gradle Plugin 9.5.3，Gradle 9.9.4，Gradle daemon JVM 25
- `minSdk 24`（Android 7.0+），`compileSdk` / `targetSdk 37`

---

## 构建

前置条件：

- JDK 25（见 `gradle/gradle-daemon-jvm.properties`）
- Android SDK Platform 37.0 与 Build-Tools 37.0.0

```bash
./gradlew assembleDebug          # 调试 APK
./gradlew assembleRelease        # 发布 APK（默认未签名）
./gradlew testDebugUnitTest      # 单元测试
./gradlew lintDebug              # Android Lint
```

发布包如需可安装，请用 `zipalign -P 16 4` 对齐后再用 `apksigner` 签名。

---

## 目录结构

```
Cookbook/
├── app/
│   ├── schemas/                     # Room 导出的数据库 schema
│   └── src/
│       ├── main/
│       │   ├── java/com/example/annapurna/   # 应用代码
│       │   └── res/                          # 布局、drawable、多语言字符串
│       ├── test/                    # JVM / Robolectric 单元测试
│       └── androidTest/             # 仪器测试
├── docs/                            # 文档与说明
├── scripts/                         # 检查与生成脚本
└── README.md
```

---

## Fork 来源与许可

- 本项目 fork 自 **[ShashankS1011/Annapurna](https://github.com/ShashankS1011/Annapurna)**（作者 Shashank Singh）。
- 代码沿用原项目的 **MIT License**，原版权声明见 [LICENSE](./LICENSE)（Copyright © 2026 Shashank Singh）。
- 应用名称、界面文案与功能已按本 fork 调整；本 fork 与原作者无关，不代表原项目的官方版本。