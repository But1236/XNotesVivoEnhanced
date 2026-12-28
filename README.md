<p align="center">
  <img src="docs/readme-banner.png" width="100%" alt="xnotes: a handwriting-first notebook for Android" />
</p>

<p align="center">
  <a href="https://github.com/shardulvs/xnotes-android/releases/latest"><img src="https://img.shields.io/github/v/release/shardulvs/xnotes-android?style=flat-square&label=release&color=blue" alt="Release" /></a>
  <a href="https://f-droid.org/en/packages/com.xnotes"><img src="https://img.shields.io/f-droid/v/com.xnotes?style=flat-square" alt="F-Droid" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-orange?style=flat-square" alt="License" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <a href="https://github.com/sponsors/shardulvs"><img src="https://img.shields.io/badge/sponsor-%E2%9D%A4-ec6cb9?style=flat-square&logo=githubsponsors&logoColor=white" alt="Sponsor" /></a>
</p>

<p align="center">
  <a href="https://f-droid.org/en/packages/com.xnotes"><img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" height="70" alt="Get it on F-Droid" /></a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/shardulvs/xnotes-android"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/fcd1807c8f8d2b8a5e27d4214ac4d472ed045598/assets/graphics/badge_obtainium.png" height="70" alt="Get it on Obtainium" /></a>
  <a href="https://play.google.com/store/apps/details?id=com.xnotes"><img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" height="70" alt="Get it on Google Play" /></a>
</p>

<p align="center">
  <img src="docs/screenshots/editor.png" width="90%" alt="The xnotes editor with a PDF open in dark mode, annotated by hand with a note, an arrow, a highlight and an underline, and page thumbnails down the left" />
  <br />
  <em>Annotating a PDF in dark mode, with the pages inverted</em>
</p>

<p align="center">
  <img src="docs/screenshots/explorer.png" width="90%" alt="The xnotes file explorer in gallery view, showing a grid of imported book covers with page counts" />
  <br />
  <em>Browsing imported PDFs in the gallery view</em>
</p>

---

<h2 align="center">XNotesVivoEnhanced（xnotes · vivo 加强版）</h2>

<p align="center">
  基于开源项目 <a href="https://github.com/shardulvs/xnotes-android">shardulvs/xnotes-android</a> 修改，专为 <strong>vivo Pad 5e + vivo Pencil 2（标准版）+ OriginOS 6</strong> 优化增强。应用名仍保持 <code>xnotes</code>，当前版本 <strong>v0.9.15</strong>。
</p>

<p align="center">
  <a href="https://github.com/But1236/XNotesVivoEnhanced"><img src="https://img.shields.io/badge/version-0.9.15-blue?style=flat-square" alt="Version 0.9.15" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-orange?style=flat-square" alt="License" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <a href="https://github.com/But1236/XNotesVivoEnhanced/issues/new"><img src="https://img.shields.io/badge/feedback-Issues-green?style=flat-square" alt="Feedback" /></a>
</p>

---

## 相比原版（shardulvs/xnotes-android）的增强与区别

### 1. 套索与截图体验合并增强
- **截图合并到套索**：移除默认工具栏上独立的截图按钮，把 **截图套索** 做成开关合入套索配置菜单。
- **自由选 / 矩形选切换**：再次点击已选中的套索图标弹出菜单，顶部可一键切换 **自由选** 或 **矩形选**（笔记页与无限画布均支持）。
- **用后切到选择**：新增开关，开启后框选到内容自动切换到“选择”工具并保留选区，方便直接拖拽/缩放。
- **选择图片开关**：新增开关，默认开启；关闭后套索会忽略图片，只选墨迹与形状等元素。
- **套索下用笔长按菜单**：在使用套索工具时（非截图套索模式），用笔长按也可直接调出 **粘贴到此处 / 粘贴图片 / 插入图片…** 菜单。

### 2. 选择工具增强
- **粘完图片后自动使用**：在选择工具配置菜单中新增开关，开启后粘贴图片完成会自动切到“选择”工具并选中刚贴入的图片。

### 3. vivo 超级拖拽 / 原子岛图片拖入
- 支持从 **vivo 超级拖拽 / 原子岛** 直接拖拽图片（含跨应用 `content://` URI 与内联 SVG）到笔记页或无限画布中，按松手位置换算坐标插入，并联动 **粘完图片后自动使用** 开关。

### 4. vivo Pencil 2（标准版）深度适配（接入官方 PenEngine SDK `1.0.0.12`）
- **双击笔身自定义**：直连 vivo 系统 `BluetoothPenService`，双击笔身直接生效并带原生震动反馈，可在 **设置 → 手写笔 → vivo Pencil 2（标准版）** 中自定义动作。
- **书写振动反馈**：接入 `VivoStylusManagerImpl.enableWritingVibrate`，提供独立开关（默认开启，跟随系统振动强度）。
- **实时低延迟笔迹预测**：接入 `VivoAlgorithmManagerImpl.computeEstimatePoint`，提供独立开关（默认开启），书写期间实时绘制预测笔尖段，不污染最终保存的笔迹。
- **实时状态与电量环**：
  - 在工具栏左上角 **返回主页（`<`）图标外圈** 绘制紧凑圆环实时显示手写笔电量（正常主题色、充电中绿色、≤20% 红色）；
  - 在 **设置 → 手写笔 → vivo Pencil 2（标准版）** 顶部实时显示手写笔型号、电量、充电状态及版本号。
- *说明*：受限于 OriginOS 6 系统白名单机制，vivo Pencil 2 笔身上下滑不会回调给第三方 App，因此本版本未包含笔身上下滑功能。

### 5. 反馈与仓库指向
- 应用内“关于”页面的仓库地址、反馈/提建议（Issue）与许可证链接均已指向本仓库：[But1236/XNotesVivoEnhanced](https://github.com/But1236/XNotesVivoEnhanced)。

---

## 原版说明（Upstream Features）

- **Ink that feels like a pen**: pressure-sensitive and low latency, with pens and highlighters.
- **Neon glow**: make any pen glow.
- **Disappearing ink**: ink that fades away on its own, great for teaching and presenting.
- **Tape**: cover answers with tape and tap to peel it back, for testing yourself.
- **Shape snapping**: draw a rough shape, hold, and it snaps clean.
- **Sharp at any zoom**: ink and PDFs stay crisp however far you zoom in.
- **Notebooks and an infinite canvas**: pages when you want structure, endless space when you don't.
- **Book layouts**: single, double or cover pages, scrolling or page flips.
- **PDF import**: bring in any PDF and write all over it.
- **Room for side notes**: widen a PDF's margins on any edge and take notes on the side.
- **Insert space**: drag anywhere on a page to open up room there, even in the middle of a PDF.
- **PDF text markups**: highlight, underline and strike out text, add comments, search it.
- **PDF colour filters**: invert, sepia, contrast, brightness, multiply and screen.
- **Images stay untouched**: filter a PDF and its photos and images keep their true colours.
- **Dark and OLED modes**: easy on the eyes at night, true black on OLED screens.
- **Real PDF export**: sharp vector output with selectable text, links and bookmarks.
- **Markdown**: write in markdown and it formats as you type.
- **Typed notes**: tables, LaTeX equations and code highlighting, right on the page.
- **Audio recording**: record a lecture as you write, and your ink replays in sync with it.
- **20+ page templates**: Cornell, planners, music staves, isometric and more.
- **Endless themes**: any accent colour, eight styles for each, dual tone and Material You.
- **Make it yours**: rearrange the toolbar, float it or dock it on any edge, and pick its size.
- **Split view**: two notes side by side.
- **A real file explorer**: grid, gallery, list, column and timeline views, with plenty to customise.
- **Your notes, your folders**: notes are saved as files in a folder you choose, not locked away in an app's database, so you stay in full control of them.
- **Works with stylus pens**: S Pen and many others.
- **Always editable**: nothing gets flattened, so every stroke can be moved, restyled or erased later.
- **Private**: open source, no account, no ads, no tracking. Your notes leave the device only if you turn on Google Drive sync.

## Stylus pens

These are the pens that users reported problems with, and support for them has been added. This is not an exhaustive list: xnotes works with many other pens as well.

How a pen's button behaves depends on what the pen reports to Android:

- **Hold:** hold the button to switch to a tool (eraser, pan) while you write, or while hovering if "Activate during hover" is on.
- **Click:** a click runs an action (toggle eraser, undo).

| Pen | Button | What you can set |
|---|---|---|
| Samsung S Pen | Hold | A tool while held |
| OnePlus Stylo | Hold and click | A tool while held, an action on a click |
| Xiaomi Focus Pen Pro | Pinch, as hold and click | A tool while pinched, an action on a quick pinch. Double-tap and slides need Xiaomi's own software ([#378](https://github.com/shardulvs/xnotes-android/issues/378)). |
| Redmi Smart Pen | Two buttons, click | An action for each button |
| Positivo Vision Pen | Two buttons, hold | A tool for each button |
| Honor Magic-Pencil 4s | Click | An action on a click |
| Huawei M-Pencil 3 | Double-tap on the barrel | An action on a double-tap |
| Lenovo Tab Pen Plus | Click | An action on a click |

You set all of these in Preferences, under Input.

**If your pen is not listed above** and its button doesn't work, install [stylus diagnostics](https://github.com/shardulvs/stylus-diagnostics/releases), record yourself pressing the button, and attach the report to a [new issue](https://github.com/shardulvs/xnotes-android/issues/new). If Android passes the button to apps at all, support can usually be added.

## Install

| Channel | |
|---|---|
| [GitHub Releases](https://github.com/But1236/XNotesVivoEnhanced/releases/latest) | Signed APK |

## Build from source

Needs JDK 17, NDK 27.0.12077973 and CMake 3.22.1.

```bash
git clone https://github.com/But1236/XNotesVivoEnhanced.git
cd XNotesVivoEnhanced
JAVA_HOME=/path/to/jdk-17 ./gradlew assembleDebug
```
