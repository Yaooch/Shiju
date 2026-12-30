# 拾句 1.4.0 开发版

本分支为待签名的源码。仓库里的 dist/Shiju.apk 和正式下载入口仍指向已发布版本。

桌面和页首沿用拾句网页标签的四格图标，原图来自 https://jade-replies-7w2k.oddparrot32.chatgpt.site/_sites/dispatch-assets/favicon.svg 。

安卓 8.0 及以上。使用系统 WebView 显示包内页面，使用浏览器登录 X。可通过 Google Play 服务授权云盘，也可直接导入评论链接。

## 首次使用

1. 安装 Shiju.apk，点「连接 Google Drive → 登录 Google」，选和 Dot 使用的云盘相同的账号。应用只申请 drive.file 权限，自动在云端「拾句同步」目录创建三个私有文件。首次打开时没有评论和主帖。无需系统文件选择器。
2. 在 Dot 配置同一文件夹的读写规则。01 存评论，02 存主帖候选和结果，03 存最新选择。打开拾句或下拉时同步。已授权旧文件的用户可继续使用原通道，改用 Google 登录时不会自动迁移旧文件。
3. 也可从分享菜单发送拾句链接或 01-评论.txt 给拾句，或粘贴评论列表，仅导入当批内容。没有 Google Play 服务仍可使用这个入口。

## 日常使用

- 评论页分为「蓝V交友」和「大V」。前者用于认识新朋友，后者用于 AI、科技、加密和前沿研究等话题。两栏分别显示剩余条数，记住上次打开的分栏。历史记录也按栏查看。点击「评论」只打开对应原帖的 X 回复框并带入当前文字，最后由本人点发送。

- 编辑任一句，点「换一句」会在本机保留各自的修改。点「评论」在浏览器的 X 回复页手动发送。评论优先用 Chrome。竖屏时请求底部 60% 高度，可上拉展开。点下一条时先结束拾句上次启动的评论窗口，再打开新的回复页，未提交的网页编辑会丢失。浏览器对高度和窗口行为的支持可能不同。浏览器之间不共享登录状态，首次使用可能需要登录 X。关闭即可继续浏览。仅打开回复页时记为已打开，未发送可在历史恢复。
- 左滑跳过，底部可以撤销。列表保留最近 24 小时，历史在本机最多保留 7 天，合计最多 1200 条。只有旧链接时按导入时间计。清应用数据会清除本机记录和文件授权。
- 「发帖」里点「连接 Buffer」，选好 X 账号后，点候选稿下的「立即发布」即提交当前文字，不再二次询问。「自己写」随时可用，独立于选稿与倒计时。未连接时保留「交给 Dot」。
- 可选安卓后台提醒采用系统调度，最短检查间隔 15 分钟，可能错过短窗口，仍请留意 Dot 消息。

## 首次连接 Buffer

1. 在「发帖 → 连接 Buffer → 获取密钥」打开 [Buffer 设置](https://publish.buffer.com/settings/api)，创建个人 API 密钥，仅选择 account:read、posts:read、posts:write。请在自己的设备上使用自己的密钥，勿发给聊天助手、写入云盘或放进源码。
2. 回到拾句，再点「连接 Buffer」，把密钥粘贴到手机的输入框并选择 X 账号。密钥由 Android Keystore 中的密钥加密后仅保存在本机，直接请求 Buffer。点账号名可断开连接。如需彻底撤销，请到 Buffer 删除此密钥。
3. 支持纯文字主帖。只在 Buffer 返回 sent 时显示「已发布到 X」。发送中会查一次状态，也可在记录里点「查状态」。结果待核实时先看 Buffer，请勿重复发。最近 50 条直发记录保存在本机。
4. 直发候选稿前，拾句会通过 Google Drive 核实该轮仍在等待并写入本轮跳过指令，读回且确认未过期后才提交 Buffer。未选稿时仍按原定时任务处理。直发失败不会自动补发。请确保任务在超时发布前读取 03 并遵守跳过指令，已提交的排期无法靠修改选择撤回。自由发帖不改变本轮任务。

## 安装和更新

[下载最新版 Shiju.apk](https://github.com/Yaooch/Shiju/releases/latest/download/Shiju.apk)，直接覆盖安装，保留原有进度。从 1.1.1 开始，检查更新无需 GitHub 账号或令牌。若曾为旧版创建专用令牌，可在 GitHub 设置中撤销。

打开拾句或回到前台时，自动从 GitHub Releases 下载最新版小安装包，成功后 6 小时内不重复检查。右上角「同步与导入 → 检查更新」可手动触发。检查过程中按钮显示「检查中…」。弹窗出现时稍等半秒再选「更新」或「稍后」，点空白处不会关闭弹窗。程序核验包名、签名和版本，只有更高版本才提示更新。每个版本在手机端使用独立文件名与安装地址，授权后再次核对选中的版本。按 Android 提示允许此来源并确认安装。若旧版首次升级时系统仍提示「已安装相同版本」，请取消，用浏览器从本页下载新版覆盖安装，无需卸载。

## 构建

Linux，JDK 21，Gradle 8.10.2，Android SDK Platform 35 与 Build Tools 35.0.0，另需 OpenSSL。设置 ANDROID_HOME 后执行 bash build.sh。输出 Shiju.apk。首次构建会生成个人签名文件及口令，默认在 ~/.shiju 下，需妥善保管。源代码包不含签名私钥。重新签名的包无法覆盖不同签名的已安装版本。发布时在 AndroidManifest.xml 递增 versionCode 和 versionName，更新页面的版本标签，并用原签名运行 bash release.sh。将 dist/Shiju.apk 与源码一起提交，用相同版本号发布正式 Release，附件名必须为 Shiju.apk。私钥和密码不得入库。

自行构建时，在 Google Cloud 启用 Drive API，配置 Google Auth Platform 的应用信息和测试账号。为包名 app.jadepool.shiju 与自己的签名证书 SHA-1 创建 Android OAuth 客户端。Google Play 服务根据包名和签名识别客户端，无需将客户端密钥放入 APK。

## 同步协议

三个 UTF-8 JSON 文本，示例见 examples。时间为 Unix 毫秒。示例仅用于本机测试，勿上传为真实候选。

- feed.rows 每行依次为字符串形式的帖子 ID、不带 @ 的账号、原文或摘要、回复、备用回复以及元数据。后两项可省。元数据可含 lane、at、blue、likes、replies、views 和来自 pbs.twimg.com/profile_images/ 的 avatar。多批按 ID 合并，最新优先。
- lane 取 friends（蓝V交友）或 creators（大V）。blue 只表示认证状态。缺省时按原帖摘要里的交友关键词归类，其余进大V。旧版本会忽略 lane。对已有 ID 补发 lane 可修正归类，保留本机编辑、换句状态和处理进度。
- posts.rounds 最新在前。每轮 id 必须唯一，换稿换 id。until 为截止时间，items 为候选正文数组，recommend 与 auto 从 1 开始，auto 为 0 表示无自动项。state 支持 open、accepted、scheduled、sent、failed、review、expired、skipped。text 为结果描述或发布正文。
- decision.round 是本轮 id。index 从 1 开始，0 表示跳过整轮，text 为选择后确认的正文，at 为提交时间。带 direct 的 index=0 表示手机接管，directIndex 为所选序号。云端跳过整轮，不自动补发，结果看手机或 Buffer。云端仅处理当前轮的有效决定。文件不能授予发布权限。


## 换环境接手

1. 先查正式 Release 和对应提交，核对 AndroidManifest.xml、assets/index.html 与 dist/Shiju.apk。以已发布包为签名核对基准。1.3.0 的 versionCode 为 9，包名为 app.jadepool.shiju。该版本在 Linux 云端构建，原签名的持久保管位置尚未确认。
2. 使用 Android SDK 的 apksigner verify --print-certs dist/Shiju.apk 查看证书。1.3.0 签名证书 SHA-256 为 `B5:F3:D0:1E:6C:43:19:1F:47:AE:3D:7B:21:A2:48:1A:FC:63:B5:77:6A:A6:FD:4D:F4:89:B8:0E:B5:92:3C:3D`。证书指纹用于比对，不能签名。
3. 发布环境应通过受保护的文件挂载提供原签名和配套口令文件。release.sh 优先读取 SIGN_KEY 指定的路径，否则从当前用户的 ~/.shiju/sign.p12 读取。只有确认该环境已保管原签名时才运行 bash release.sh。不要用 build.sh 新建的签名替代。仓库、日志、聊天和同步目录都不存凭据。
4. 用下方离线测试确认分栏、编辑、历史和 X 回复链接。运行 release.sh 后再次核对版本和证书，在原安装上测试升级和登录。成功后才更新正式 APK 和 Release，记录版本与提交。授权的构建环境发生变化时在项目文档更新非敏感交接信息。

## 离线测试

在本目录使用安装了 Playwright 和 Chromium 的 Python 环境执行 python tests/ui.py。测试用模拟接口，不连接真实云盘或 X。样例时间只用于测试，可在运行前将 02 的 until 设为当前毫秒加 300000。
