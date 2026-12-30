# 新建图文动态发布功能方案设计（R4 Design Specification）

> **文档定位**：HyperBili（`bdFun-hyperos4`）新增「发布纯文字 / 图文动态」功能的完整端到端技术与交互设计方案（R4-Doc）。
> **范围声明**：本轮**仅输出设计方案**，**禁止提前编写任何新建动态的 Kotlin 业务代码**。文中涉及的所有既有类、方法签名、文件路径与分层约束均对照当前仓库真实源码核实。

---

## 一、现状盘点与可复用基座

HyperBili 目前已经具备动态流浏览/互动以及评论发图/@/表情等基础能力，新建图文动态可直接复用或抽离以下现成基座：

| 现有组件 | 真实源码路径 | 当前能力与可复用点 |
| :--- | :--- | :--- |
| **动态发布接口骨架** | `infra/bili/.../FeedActionApi.kt` | 已实现 `repostDynamic(id, message)`，调用 `POST /x/dynamic/feed/create/dyn`；内部 `postFeedAction(path, body, params)` 已封装 `csrf` 非空校验（`-101`）、`ensureBuvid()`、Query 参数（`csrf`、`platform=web`、`x-bili-device-req-json`、`x-bili-web-req-json`）、`Referer/Origin` 头及 `upload_id = "${mid}_${epochSec}_${rand4}"` 生成逻辑。 |
| **BFS 图片上传基座** | `infra/bili/.../CommentApi.kt:165` | 已实现 `uploadCommentImage(uri: Uri)`，调用 `POST https://api.bilibili.com/x/dynamic/feed/draw/upload_bfs`（multipart `file_up` + `csrf` + `category=daily` + `biz=new_dyn`），使用 `BitmapFactory.Options().apply { inJustDecodeBounds = true }` 读取宽高防 OOM，并解析 `image_url`/`image_width`/`image_height`/`img_size`。 |
| **评论发图仓储模式** | `core/domain/.../CommentImageRepository.kt`<br>`infra/bili/.../BiliCommentImageRepository.kt` | 已建立「`core:domain` 声明纯接口（使用 `String` 引用 URI）→ `infra:bili` 转为 `android.net.Uri` 上传」的跨层隔离范式。 |
| **@ 提及搜索与富文本区间** | `infra/bili/.../SearchApi.kt:184` (`mentionUsers`)<br>`app/.../feature/comment/application/CommentComposerStateHolder.kt`<br>`app/.../presentation/comment/composer/CommentMentionPicker.kt` | `mentionUsers` 已接通 `/x/polymer/web-dynamic/v1/mention/search`；`CommentComposerStateHolder` 的 `CommentDraftMention(start, endExclusive, name, mid)` 区间跟踪算法与 `setDraft()` 光标防破坏删改逻辑可直接抽离复用。 |
| **表情面板与资源加载** | `core/application/.../EmojiPanelStateHolder.kt`<br>`core/application/.../EmoteStore.kt` | 已有 B 站官方表情包持久化与面板状态机，可在动态编辑器中直接挂接。 |
| **动态流状态与容器** | `core/domain/.../FeedPageRepository.kt`<br>`app/.../feature/feed/application/FeedStateHolder.kt`<br>`app/.../di/DynamicFeedSlots.kt` | 维护各分类（`all`/`video`/`pgc`/`up`）独立列表缓存与刷新逻辑；发布成功后可直接回插或刷新 `"all"` Tab 状态。 |
| **动态页顶栏与主壳** | `app/.../presentation/shell/MainFeedChrome.kt`<br>`app/.../presentation/feed/FeedTopBar.kt`<br>`app/.../presentation/feed/FeedScreen.kt` | 动态页采用 `MainTopBarChrome` 渐进模糊顶栏 + `FeedTopBar` 玻璃分段胶囊 + `HorizontalPager`，进入 UP 页时随 `dynamicUpProgress` 让位。 |

---

## 二、B 站图文动态发布接口调研与完整契约

### 2.1 接口 1：BFS 动态图片上传

- **Endpoint**：`POST https://api.bilibili.com/x/dynamic/feed/draw/upload_bfs`
- **认证与请求头**：
  - Cookie：`SESSDATA`、`bili_jct`、`buvid3`/`buvid4`（由 `HttpClients` 挂载 `BiliCookieJar` 自动携带；上传前须确保 `csrf.isNotBlank()` 且调用 `ensureBuvid()`）。
  - Headers：`User-Agent: BILI_UA`、`Referer: https://www.bilibili.com/`、`Origin: https://www.bilibili.com`。
- **请求体（`multipart/form-data`）**：
  - `file_up`：图片二进制流，文件名带正确扩展名（`.jpg` / `.png` / `.webp` / `.gif`）及 `Content-Type`（`image/jpeg`、`image/png`、`image/webp`、`image/gif`）。
  - `csrf`：`bili_jct` 校验值。
  - `category`：`daily`。
  - `biz`：`new_dyn`（图文动态与动态评论发图均使用此 `biz`）。
- **单图规格限制与端侧约束**：
  - 格式支持：JPEG / PNG / WEBP / GIF（Android 相册的 `HEIC`/`HEIF` 需在端侧解码重编码为 JPEG 再上传，否则 B 站 BFS 服务端或 Web 端展示存在兼容风险）。
  - 体积上限：B 站 Web 端单图通常限制 `<= 20 MB`，动态最多 **9 张**。端侧策略：非 GIF 图片若长边 `> 4096px` 或体积 `> 5 MB`，通过采样率缩放 + 质量压缩控制在合理体积内；GIF 若超过 `10 MB` 提示过大拒绝选择，保留帧动画不转码静态图。
- **响应体结构**：
  ```json
  {
    "code": 0,
    "message": "0",
    "ttl": 1,
    "data": {
      "image_url": "https://i0.hdslb.com/bfs/new_dyn/xxxx.jpg",
      "image_width": 1280,
      "image_height": 960,
      "img_size": 245.6
    }
  }
  ```
- **接口抽取建议**：将 `CommentApi.kt:165` 中的上传核心抽离为共享函数 `BiliApiContext.uploadDynamicBfsImage(uri: Uri): UploadedDynamicImage`（返回强类型结构体，不提前序列成 JSON 字符串），`uploadCommentImage` 保持返回评论所需的 `JSONArray.toString()` 兼容原调用方。

---

### 2.2 接口 2：创建文字 / 图文动态

- **Endpoint**：`POST https://api.bilibili.com/x/dynamic/feed/create/dyn`
- **Query 参数**（与 `FeedActionApi.kt:repostDynamic` 完全对齐）：
  - `csrf`：`bili_jct`
  - `platform`：`web`
  - `x-bili-device-req-json`：`{"platform":"web","device":"pc"}`
  - `x-bili-web-req-json`：`{"spm_id":"333.999"}`
- **鉴权与签名机制说明**：
  - 该 Web 接口走 **Cookie（`SESSDATA`）+ `csrf`（Query）+ `buvid3`/`buvid4` + `Origin/Referer`** 校验，**无需 WBI 签名**。
  - 若会话无 `buvid3`，调用既有 `ensureBuvid()`（请求 `/x/frontend/finger/spi`）补齐后再发请求，防止触发风控拦截。
- **请求体 JSON 契约（`application/json`）**：

  1. **纯文字动态（`scene = 1`）**：
     ```json
     {
       "dyn_req": {
         "content": {
           "contents": [
             { "raw_text": "今天听到的神曲 ", "type": 1, "biz_id": "" },
             { "raw_text": "@某个UP ", "type": 2, "biz_id": "123456" },
             { "raw_text": "[doge]", "type": 1, "biz_id": "" }
           ]
         },
         "scene": 1,
         "upload_id": "{mid}_{epochSec}_{rand4}",
         "meta": {
           "app_meta": {
             "from": "create.dynamic.web",
             "mobi_app": "web"
           }
         },
         "option": {
           "up_choose_comment": 0,
           "close_comment": 0
         }
       }
     }
     ```
     > **关键细节 — `contents` 分段拼装**：有 `@` 提及时，不能只把整个正文塞进单一 `type = 1` 节点，而应按 `DraftMention` 的 `[start, endExclusive)` 区间切分为有序片段：普通文字段 `type = 1, biz_id = ""`，提及段 `type = 2, biz_id = mid.toString(), raw_text = "@昵称 "`（与官方 Web 编辑器及转发规范一致，确保接收方收到 `@` 通知且动态卡片可点击高亮跳转）。

  2. **图文动态（`scene = 2`）**：
     ```json
     {
       "dyn_req": {
         "content": {
           "contents": [
             { "raw_text": "分享一组截图", "type": 1, "biz_id": "" }
           ]
         },
         "scene": 2,
         "pics": [
           {
             "img_src": "https://i0.hdslb.com/bfs/new_dyn/xxxx.jpg",
             "img_width": 1280,
             "img_height": 960,
             "img_size": 245.6,
             "img_tags": []
           }
         ],
         "upload_id": "{mid}_{epochSec}_{rand4}",
         "meta": {
           "app_meta": {
             "from": "create.dynamic.web",
             "mobi_app": "web"
           }
         },
         "option": {
           "up_choose_comment": 0,
           "close_comment": 0
         }
       }
     }
     ```
     > **字段校验要点**：
     > - `scene = 2` 时 `pics` 必须非空（1..9 项）；纯图无文字时 `content.contents` 传空数组 `[]` 或省略 `content` 中空字符串项（禁止传 `raw_text = ""` 空节点，部分风控版本会报 `-400`）。
     > - `upload_id` 在同一发布会话重试前应保持稳定（防弱网超时重发产生重复动态），仅当用户修改正文/图片后重新生成。

- **响应体契约**：
  ```json
  {
    "code": 0,
    "message": "0",
    "ttl": 1,
    "data": {
      "dyn_id_str": "1045678901234567890",
      "dyn_type": 2,
      "dyn_rid": 987654321
    }
  }
  ```

### 2.3 错误码矩阵与恢复策略

现有 `BiliException.kt:apiMessage()` 仅覆盖了 `-101 / -352 / -412 / -400 / -403 / -404 / 62002 / 62004`，新建动态需在 `FeedActionApi.kt` / `BiliException.kt` 补充以下动态专用错误处理：

| 错误码 | 含义 | 可重试性 | 客户端提示与状态恢复策略 |
| :--- | :--- | :--- | :--- |
| **`-101`** | 账号未登录或 `SESSDATA` 失效 | 否（需重登） | 保留当前草稿本地暂存，弹窗引导重新登录 |
| **`-111`** | `csrf` 校验失败（`bili_jct` 缺失或过期） | 否（需刷新会话） | 提示「登录凭证已过期，请重新登录」，保留草稿 |
| **`-509`** | 请求过于频繁（动态发布限流） | **是**（退避后重试） | 提示「操作太快啦，请稍后再试」，保留正文与**已上传成功的图片 URL**，不重置上传进度 |
| **`-352` / `-412`** | 风控拦截 / 需要人机校验 | 否（暂缓） | 提示「触发 B 站安全校验，请稍后再试」，保留草稿 |
| **`4101134`** | 动态内容包含敏感词或命中社区审核拦截 | 否（需改稿） | 保留完整草稿停留在编辑器，高亮提示「内容包含受限词汇或未通过校验，请修改后重试」 |
| **`2200001`** | 动态发布失败（常见于参数格式非法、空内容、图片字段缺失或账号受限） | 视文案而定 | 透传服务端 `message`（fallback 为「发布失败，请检查文字与图片」），保留已上传图片供重试 |
| **`4100000` / `4101105`** | 账号禁言/封禁或无发动态权限 | 否 | 透传服务端原因，禁用提交并允许保存本地草稿 |

---

## 三、跨模块分层与合规架构设计

严格对照 `tools/check-layering.py`、`tools/check-module-graph.py` 与 `KotlinSizeAudit`（单文件 `<= 400` 行、单函数/lambda `<= 80` 行、参数 `<= 12` 个）：

### 3.1 模块依赖与接口映射

```
:core:model       ── 纯数据模型（DynamicPublishDraft, DynamicUploadedImage, DynamicPublishResult...）
     ▲
:core:domain      ── 仓储接口（DynamicPublishRepository）与纯业务规则（DynamicPublishPolicy）
     ▲
:core:application ── 状态机（DynamicComposerStateHolder）或置于 app/feature/feed/application
     ▲
:infra:bili       ── BiliDynamicPublishRepository + FeedActionApi.createDynamic + BFS 上传抽离
     ▲
:app (DI/Shell)   ── AppContainer 装配依赖，传入 Feed / DynamicComposer 路由
```

1. **`:core:model`**（新增 `core/model/.../feed/DynamicPublishModels.kt`）：
   - `DynamicImageUploadState`（`Pending` / `Uploading` / `Uploaded(url, width, height, sizeKb)` / `Failed(message)`）
   - `DynamicDraftImage`（`localId: String`, `uriRef: String`, `isGif: Boolean`, `uploadState: DynamicImageUploadState`）
   - `DynamicDraftMention`（`start`, `endExclusive`, `name`, `mid` —— 可与评论区 `@` 结构统一或同构）
   - `DynamicPublishSpec`（`text: String`, `mentions: List<DynamicDraftMention>`, `images: List<DynamicUploadedImage>`, `closeComment: Boolean`, `uploadId: String`）
   - `DynamicPublishResult`（`dynamicId: String`, `dynamicType: Int`）
   - *约束检查*：零 `android.*` / `androidx.*` / `org.json.*` / `okhttp3.*` 导入。

2. **`:core:domain`**（新增 `DynamicPublishRepository.kt` & `DynamicPublishPolicy.kt`）：
   - `DynamicPublishRepository` 接口：
     - `suspend fun uploadImage(uriRef: String): Outcome<DynamicUploadedImage>`
     - `suspend fun publishDynamic(spec: DynamicPublishSpec): Outcome<DynamicPublishResult>`
     - `suspend fun searchMentionUsers(keyword: String): Outcome<List<SearchUser>>`（复用 `BiliSearchRepository.mentionUsers` 能力，避免让 presentation 直接依赖 `infra`）
   - `DynamicPublishPolicy` 纯规则函数（可 100% JVM 单测）：
     - `MAX_IMAGES = 9`、`MAX_TEXT_LENGTH = 2000`
     - `canPublish(text, images, uploadingCount, submitting): Boolean`
     - `buildContentSegments(text, mentions): List<DynamicContentSegment>`（将 `@` 区间精准拆分为 `Text(type=1)` 与 `Mention(type=2)`，处理边界重叠与尾部文本）
     - `classifyPublishError(code: Int, message: String): DynamicPublishErrorKind`（区分 `NeedLogin`、`RateLimited`、`ContentBlocked`、`Unknown`）

3. **`:infra:bili`**：
   - `BfsUploadApi.kt`（或扩展 `FeedActionApi.kt`）：抽取 `uploadDynamicBfsImage(uri: Uri)`，包含图片格式探测、非 GIF 大图采样缩放压缩、读取最终 `inJustDecodeBounds` 宽高、Multipart 上传与 `code != 0` 时抛出带明确 `BiliException(code, ...)`；同时 `CommentApi.uploadCommentImage` 复用该通道。
   - `FeedActionApi.kt`：新增 `BiliApiContext.createDynamic(spec: DynamicPublishSpec): DynamicPublishResult`，根据 `spec.images.isEmpty()` 自动路由 `scene = 1` 或 `scene = 2`，复用 `postFeedAction`（改造 `postFeedAction` 返回 `JSONObject` 的 `data` 字段以读取 `dyn_id_str`，`favoriteDynamic`/`repostDynamic` 零破坏兼容）。
   - `BiliDynamicPublishRepository`：实现 `DynamicPublishRepository`，统一使用 `biliOutcome { ... }` 包装异常。

4. **`:app`（`feature/feed/application` + `presentation/feed`）**：
   - **严守 `check-layering.py`**：
     - `app/.../feature/feed/application/DynamicComposerStateHolder.kt`（application 层）严禁导入 `android.*`、`androidx.*`、`okhttp3.*`、`org.json.*`、`@Composable`、`infra.*`。
     - `app/.../presentation/feed/composer/*`（presentation 层）严禁直接调用 `AppGraph.api`、`infra.bili.*`、`okhttp3.*` 或 `org.json.*`；所有网络操作必须通过 `DynamicComposerStateHolder` → `DynamicPublishRepository` 完成；`AppGraph` 只在最外层路由入口注入依赖（或通过 `DynamicComposerDependencies` 参数传入）。

### 3.2 `KotlinSizeAudit`（400 / 80 / 12）文件与参数拆分规划

为确保未来实施时零审计违规，提前给出精确的文件拆分蓝图：

| 文件（建议路径） | 预估行数 | 职责 | 关键防超限措施 |
| :--- | :--- | :--- | :--- |
| `feature/feed/application/DynamicComposerStateHolder.kt` | ~260 L | 状态流 `MutableStateFlow<DynamicComposerUiState>`、图片队列/并发上限 `Semaphore(3)`、发布状态机、`@` 区间编辑 | 将纯文本分段与字数校验委托给 `:core:domain:DynamicPublishPolicy`，保持每个方法 `< 50` 行。 |
| `presentation/feed/composer/DynamicComposerContract.kt` | ~60 L | UI 聚合参数对象：`DynamicComposerContent`、`DynamicComposerActions`、`DynamicImageGridActions` | **解决 12 参数红线**：所有 Composable 参数封装为 `3~5` 个分组对象，绝不平铺回调。 |
| `presentation/feed/composer/DynamicComposerSheet.kt` | ~180 L | 编辑器外层模态 Sheet / 全屏面板骨架、顶栏「取消 / 发布」按钮、未保存退出二次确认弹窗 | 不直接内联网格与工具栏实现，仅组合子组件（单个 Composable `< 60` 行）。 |
| `presentation/feed/composer/DynamicComposerEditorBody.kt` | ~150 L | 正文输入框（支持 `@` 高亮渲染）、实时字数统计、超限提示、行内 `@` 浮层触发 | 复用 `CommentComposerTextField` 的 `VisualTransformation` / 光标同步经验。 |
| `presentation/feed/composer/DynamicImagePickerGrid.kt` | ~200 L | 3x3 九宫格预览、图片上传遮罩与进度态、单图失败重试按钮、删除/左移/右移调序、添加占位格 | 单张图格抽取 `DynamicImageSlotItem`（`< 55` 行），控制嵌套 Lambda 行数。 |
| `presentation/feed/composer/DynamicComposerToolbar.kt` | ~120 L | 底部工具栏：`@` 提及按钮、表情面板开关、选图按钮、评论权限切换（允许/关闭评论）、草稿提示 | 状态开关绑定 `DynamicComposerActions`。 |
| `infra/storage/.../FileDynamicDraftStore.kt` | ~100 L | 本地 JSON 草稿暂存（文本、mentions、本地持久化图片 URI 引用） | 独立小文件，遵循 `:infra:storage` 边界。 |

---

## 四、完整交互入口与用户流程设计

### 4.1 入口定位与未登录拦截（HyperOS 4 + CoolApk 风格）

- **入口位置**：
  - 主壳动态页（`MainFeedChrome.kt` + `FeedTopBar.kt`）：在 `FeedTopBar` 顶栏右侧（与左侧/居中 `NeoGlassChannelCapsule`「全部 / 视频 / 番剧」保持同一水平基线）放置一颗 **40dp 玻璃圆形「+ / 撰写」胶囊按钮**（`TeakGlassSurface`），视觉语言与搜索/更多按钮一致，不遮挡卡片列表且避免在底栏增加额外负担。
  - **UP 模式避让**：当用户点击某位 UP 头像进入 UP 详情过渡（`shell.ui.dynamicUpProgress` > 0）时，撰写按钮跟随 `MainFeedChrome` 的 `barAlpha` 与 `showSegments` 同步淡出与摘除命中测试，防止遮挡 UP 页头像栏。
  - **宽屏 / 折叠屏适配**：在 `FeedGrid.kt` 宽屏分栏模式下入口仍在顶栏右侧固定，编辑面板以居中悬浮大卡片（`HyperWindowDialog` 风格，最大宽度 `560dp`）或底部模态页弹出，保持单手/双手操作舒适度。
- **未登录拦截**：
  - 点击撰写按钮时先检查会话状态（`loggedIn`）：若未登录，**不打开编辑器**，直接弹出轻量提示或跳转现有登录流（复用 `FeedScreen.kt` 的 `onNeedLogin` 回调），避免用户写完图文才发现无法发布。

### 4.2 完整编辑与上传流程图

```
[点击撰写按钮] ──(未登录)──▶ [Toast提示并触发 onNeedLogin]
       │
   (已登录：检查本地是否有未发布草稿，若有则自动恢复并提示"已恢复上次草稿")
       ▼
[打开 DynamicComposerSheet]
  ├── 正文输入：字数计数 (n / 2000)、输入 "@" 或点 "@" 按钮拉起 MentionPicker、点表情按钮切换 EmojiPanel
  ├── 多图选择：PickMultipleVisualMedia(maxItems = 9 - 当前图数)
  │      ├── 选中后立即入列（状态 = Uploading），展示本地缩略图 + 半透明加载态
  │      ├── 后台 IO 线程：inJustDecodeBounds 探测 → 非 GIF 超阈值压缩采样 → Semaphore(3) 并发传 BFS
  │      ├── 单图成功：状态 = Uploaded(img_src, width, height, sizeKb)，保留本地预览防闪图
  │      └── 单图失败：角标显示红色重试图标，支持点击单张重传或点"✕"移除
  ├── 排序与调整：支持单图点击放大预览、长按/左右箭头微调九宫格顺序（仅重排列表顺序，不重复上传！）
  └── 点击「发布」：
         ├── 若仍有图片处于 Uploading：Toast 提示"正在等待图片上传完成"或自动进入 WaitingUpload 状态待上传全绿后自动提交
         ├── 若存在 Failed 图片：阻止提交并高亮失败图片提示"请先重试或移除上传失败的图片"
         ├── 校验通过 → 状态机切为 Submitting（锁定发布按钮防连点，顶部/按钮展示加载菊花）
         └── 调用 DynamicPublishRepository.publishDynamic(spec)
                ├── Success(dynId) → 清理本地草稿 → 关闭编辑器 → 触发 FeedStateHolder 乐观插卡/刷新 → Toast"动态已发布"
                └── Failure(error) → 恢复可编辑态（保留正文与已上传图片 URL）→ 按错误码矩阵精准提示
```

### 4.3 退出保护与本地草稿暂存

- **空内容直接退出**：正文为空且图片列表为空时，点取消 / 系统返回键 / 下滑关闭直接收起 Sheet。
- **有未保存内容二次确认**：当存在非空文本或已选图片时，拦截返回手势（`BackHandler`），弹出 `HyperWindowDialog` 提供三选项：**「保存草稿并退出」**、**「放弃编辑」**、**「继续编辑」**。
- **防意外丢失**：每次文本/图片列表变更防抖（500ms）写入 `FileDynamicDraftStore`（仅存文本、mentions、`content://` 持久化 URI 或应用缓存副本路径及已上传 `img_src`），仅在发布成功或用户明确选择「放弃编辑」时清空。

---

## 五、边界条件、异常恢复与防坑设计

1. **弱网半成功（部分图片上传成功、部分失败）**：
   - 每张 `DynamicDraftImage` 独立持有 `uploadState`。9 张图中 7 张成功、2 张失败时，**已成功的 7 张保留 `Uploaded(url, ...)` 状态与服务端 URL**；用户点击失败图上的重试或"一键重传失败图片"时，仅重新发起那 2 张的上传请求。
   - 若图片全绿但最终 `create/dyn` 因 `-509` 或网络抖动失败，重试提交时**直接复用已上传的 `pics` 列表**，不重新上传图片。
2. **图片权限与相册 URI 失效（Android 17 Photo Picker）**：
   - 通过 `PickMultipleVisualMedia` 返回的临时 `content://` URI 在部分情况下进程重启后权限失效。在选图回调入列时，立即将压缩后的临时上传文件或原图异步拷贝至 `appContext.cacheDir/dynamic_drafts/`（由存储配额控制并随草稿清理回收），保证草稿恢复与失败重传 100% 可读且不占外部存储权限。
3. **超大图片与 OOM 防护**：
   - 严禁直接 `openInputStream().readBytes()` 后再做全图解码（如 2 亿像素原图一次性读入 `ByteArray` 叠加 `Bitmap` 解码极易 OOM）。
   - 必须先用 `contentResolver.openInputStream(uri)` 配合 `BitmapFactory.Options(inJustDecodeBounds = true)` 读取原始宽高与 Exif 旋转方向；若非 GIF 且 `max(w, h) > 4096` 或原文件 `> 5MB`，按 `inSampleSize` 降采样解码为 `RGB_565`/`ARGB_8888` 并旋转校正方向后压缩输出至有限缓冲文件再上传。
4. **协程取消与内存释放**：
   - 上传协程绑定到编辑器生命周期的子 `CoroutineScope`；用户删除单张正在上传的图片时，仅 `cancel()` 该张图片对应的 `Job`；用户放弃草稿退出时，取消全部挂起上传并删除对应缓存临时文件。
5. **重复提交与幂等防护**：
   - 状态机引入原子 `submitting` 锁，`beginPublish()` 在 `Submitting` 或 `WaitingUpload` 期间忽略重复点击；
   - 同一草稿会话绑定固定 `upload_id`（仅在成功或修改内容后重置），结合 B 站后端 `upload_id` 去重窗口降低网络超时重发导致的双倍动态风险。
6. **发布后动态列表同步（`FeedStateHolder`）**：
   - 发布成功后，若当前用户停留在动态页 `"all"` Tab：优先由 `FeedStateHolder` 执行 `refresh(loggedIn = true)` 并在刷新前将列表平滑滚回顶部（`listState.animateScrollToItem(0)`），确保能看到服务端真实渲染的动态卡片（含 `id_str`、时间、图片 CDN 缩略图与点赞/评论计数器），同时避免自己拼装残缺 `FeedItem` 导致点击详情/删除出现字段不一致。

---

## 六、后续实施与验证清单（Implementation & QA Checklist）

当后续启动 R4 业务代码实现时，按以下清单逐项闭环验收：

### 6.1 单元测试与静态门禁
- [ ] **`:core:domain:test`**：`DynamicPublishPolicyTest` 覆盖空内容拦截、9 图上限、超长正文截断/校验、`@` 区间切分（含头部/中间/尾部/连续 `@` 边界）、错误码分类。
- [ ] **`:infra:bili:testDebugUnitTest`**：`FeedActionApiDynamicTest`（MockWebServer）验证 `scene=1` 纯文字与 `scene=2` 图文 `pics` JSON 结构、`contents` type=1/2 分段、`csrf`/`buvid` 校验、`-101`/`-111`/`-509`/`4101134`/`2200001` 错误码映射及 BFS 上传响应解析。
- [ ] **`:app:testDebugUnitTest`**：`DynamicComposerStateHolderTest` 验证并发限流（最多 3 路）、单图失败重传复用已成功图片、弱网提交失败保留 URL、防重复提交锁、草稿恢复与取消释放协程。
- [ ] **架构与尺寸门禁**：运行 `checkLayering`（含 `tools/check-layering.py`、`tools/check-module-graph.py`、`:tools:kotlin-audit:checkKotlinSizes`），保证新增文件全量 `0` 违规（单文件 `<= 400` L、callable `<= 80` L、参数 `<= 12` 个）。

### 6.2 实机集成验证（HyperOS 4 设备）
- [ ] 未登录态点击顶栏撰写按钮 → 正确拦截并引导登录。
- [ ] 纯文字 + `@` 关注人 + 官方表情发布 → 列表中可见且 `@` 高亮可点进对方空间、对方收到提及通知。
- [ ] 选 9 张混合格式图片（含大图 / PNG / GIF）→ 并发上传不 OOM、支持删改调序、断网复现单图失败重传、恢复网络后直接发布成功并刷新信息流。
- [ ] 退出二次确认与进程重建草稿恢复工作正常。
