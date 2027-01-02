# bdFun

Bilibili Android 客户端业务领域词汇表；仅定义跨模块共享的领域概念与唯一术语，不包含实现细节。

## Language

### 播放页与后台交接

**Player Page**:
承担在线音视频播放的独立页面宿主（视频详情页、竖屏视频流或直播间），不含本地视频页。
_Avoid_: Video container, player host, playback screen

**Returning To Player**:
关闭当前播放页后会直接回到栈内前一个 Player Page 的场景，此时退页不得交棒或缩入小窗。
_Avoid_: Nested video, fromVideoPage, openedFromVideoPage

**Video Browsing Stack**:
在单个 **Player Page** 会话内通过相关推荐或历史卡片连续切换视频形成的返回链（区别于嵌套打开的新 **Player Page**）；只要栈内仍有上一条视频，返回即属于 **Returning To Player**。
_Avoid_: Related history, nested activity chain

**Leave All Pages**:
直接清回首页并离开整个播放页栈的退出意图；覆盖 **Returning To Player**，除非本次退出成功进入系统小窗。
_Avoid_: Open home reset, force home exit

**Background Hand-Off**:
播放页退出销毁后，由后台唱片或直播后台音频接管运行中的播放器实例以延续声音播放。
_Avoid_: Handover, transfer playback, detach transfer

**Background Keep-Alive**:
页面即将进入后台或小窗时预启动的后台播放保活状态。
_Avoid_: Service warmup, background lock

**Picture-in-Picture (PiP)**:
播放页缩入的系统悬浮小窗；全进程同一时刻至多存在一个活跃小窗。
_Avoid_: Mini window, floating player

### 听视频与后台播放

**Audio-Only Mode**:
主动关闭视频画面渲染、仅保留音频输出并与听视频队列联动的播放模式。
_Avoid_: Music mode, background audio flag

**Floating Disc**:
后台接管生效后展示在应用页面上的悬浮唱片控件。
_Avoid_: Mini bar, floating vinyl
