# 拾句 1.1.0

桌面和页首沿用拾句网页标签的四格图标，原图来自 https://jade-replies-7w2k.oddparrot32.chatgpt.site/_sites/dispatch-assets/favicon.svg 。

安卓 8.0 及以上。界面用系统 WebView 加载包内单页，Java 处理文件选择、网页回复和可选提醒。使用系统文件选择器的单文件授权，不要求整个云盘或手机存储的访问权。X 登录状态由浏览器管理。应用不含账号密钥、统计 SDK 或 X API 客户端。

## 首次使用

1. 在手机上安装或启用 Google Drive，登录放有「拾句」文件夹的账号。用平时的默认浏览器登录 X，确认账号。建议使用 Chrome。
2. 安装 Shiju.apk，打开「连接 Google Drive → 选择云盘文件」。在系统文件选择器侧栏打开 Google Drive → 我的云端硬盘 → 拾句，长按选择三个 TXT 文件。若不能多选，用右上角同步按钮逐一选择。请直接选择云端原文件，下载副本不会跟着更新。03 需要写入权限。
3. 连接后打开拾句或下拉刷新。01 存评论，02 存主帖候选和结果，03 存最新选择。初始文件为空。显示旧内容时，先在 Drive 确认文件已同步。网络和文件提供程序可能有缓存。
4. 已有拾句链接可以直接从分享菜单发送给拾句，或在右上角「同步与导入」粘贴。旧格式通常只有一句。若导入单条 X 链接需自己补评论。

## 日常使用

- 编辑任一句，点「换一句」会在本机保留各自的修改。点「评论」在浏览器的 X 回复页手动发送。支持的浏览器以约七成高度打开，实际高度由浏览器决定。关闭即可继续浏览。仅打开回复页时记为已打开，未发送可在历史恢复。
- 左滑跳过，底部可以撤销。列表保留最近 24 小时，历史在本机最多保留 7 天，合计最多 1200 条。只有旧链接时按导入时间计。清应用数据会清除本机记录和文件授权。
- 「发帖」可编辑、选一条或全部跳过。提交后请看 Dot 确认。应用会把选择写入 03，只有云端执行任务读取该记录并回写结果后才算处理。时间紧或改变主意请直接通知 Dot。手机不自动发帖，倒计时结束也不等于已发送。选择按最新一轮处理。
- 可选安卓后台提醒采用系统调度，最短检查间隔 15 分钟，可能错过短窗口，仍请留意 Dot 消息。

## 私有更新

1. 安装 1.1.0 后打开右上角同步按钮，点「连接 GitHub 更新 → 去创建」。使用能访问 Yaooch/Shiju 的账号。
2. 在 GitHub 的 Repository access 选 Only select repositories，只选 Shiju。Contents 设为 Read-only，保留系统附带的 Metadata 只读，其他权限不选。到期时间可自行缩短。
3. 生成后仅粘贴回拾句的本机授权框，点「保存并检查」。首次连通并验证安装包后，使用 Android Keystore 在本机加密保存。不要把令牌发给别人或写进项目。要撤销访问可在 GitHub 删除令牌，在拾句的「授权」中断开。
4. 打开拾句或返回前台时自动检查，两次成功检查间隔至少 6 小时。也可点「检查更新」。程序读取私有仓库默认分支的 dist/Shiju.apk，对包名、签名和版本进行核验。仅更新更高版本，发现新版后点「更新」，按 Android 提示允许此来源并确认安装。不会静默安装。

## 构建

Linux，JDK 21，Android SDK Platform 35 与 Build Tools 35.0.0，另需 zip 和 OpenSSL。设置 ANDROID_HOME 后执行 bash build.sh。输出 Shiju.apk。也可分别设置 ANDROID_JAR 和 BUILD_TOOLS。首次构建会生成个人签名文件及口令，默认在 ~/.shiju 下，需妥善保管。源代码包不含签名私钥。重新签名的包无法覆盖不同签名的已安装版本。发布时在 AndroidManifest.xml 递增 versionCode 和 versionName，更新页面的版本标签，并用原签名运行 bash release.sh。成功后将 dist/Shiju.apk 与源码一起提交至默认分支。私钥和密码不得入库。

## 同步协议

三个 UTF-8 JSON 文本，示例见 examples。时间为 Unix 毫秒。示例仅用于本机测试，勿上传为真实候选。

- feed.rows 每行依次为字符串形式的帖子 ID、不带 @ 的账号、原文或摘要、回复、备用回复以及元数据。后两项可省。元数据可含 at、blue、likes、replies、views 和来自 pbs.twimg.com/profile_images/ 的 avatar。多批按 ID 合并，最新优先。
- posts.rounds 最新在前。每轮 id 必须唯一，换稿换 id。until 为截止时间，items 为候选正文数组，recommend 与 auto 从 1 开始，auto 为 0 表示无自动项。state 支持 open、accepted、scheduled、sent、failed、review、expired、skipped。text 为结果描述或发布正文。
- decision.round 是本轮 id。index 从 1 开始，0 表示跳过整轮，text 为选择后确认的正文，at 为提交时间。云端仅处理当前轮的有效决定。文件不能授予发布权限。


## 离线测试

在本目录使用安装了 Playwright 和 Chromium 的 Python 环境执行 python tests/ui.py。测试用模拟接口，不连接真实云盘或 X。样例时间只用于测试，可在运行前将 02 的 until 设为当前毫秒加 300000。
