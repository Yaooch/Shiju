# 拾句

[下载最新版 Shiju-Next.apk](https://github.com/Yaooch/Shiju/releases/latest/download/Shiju-Next.apk) · [查看发布记录](https://github.com/Yaooch/Shiju/releases)

安卓 8.0 及以上。1.4.0 起使用新包名和签名。已安装 1.4.0 或更高版本时，点右上角同步图标，选择「检查更新」，按系统提示完成安装。首次更新可能需要授权拾句安装应用。

旧版 1.3.0 与新版可并存，登录信息和本地进度独立。保留的 [Shiju.apk](https://github.com/Yaooch/Shiju/releases/download/v1.3.0/Shiju.apk) 仅供旧版使用。

## 首次使用

点「登录 Google」，选择原来保存拾句内容的账号并确认授权。拾句会自动查找已有的同步目录，读取评论和主帖。打开应用、返回前台或下拉时刷新。授权失效时，在「同步设置 → 更多选项」里点「重新授权 Google」。需要手动导入评论或开启主帖提醒时，展开「更多选项」。

登录使用原项目的 Android OAuth 客户端和 drive.file 权限。请使用已授权拾句访问原有同步内容的账号。连接时不会创建或覆盖云盘文件，连接失败保留原有数据。

## 日常使用

- 评论页分为「蓝V交友」和「大V」。前者用于认识新朋友，后者用于 AI、科技、加密和前沿研究等话题。两栏分别显示剩余条数，记住上次打开的分栏。历史记录也按栏查看。点击「评论」只打开对应原帖的 X 回复框并带入当前文字，最后由本人点发送。

- 编辑任一句，点「换一句」会在本机保留各自的修改。点「评论」在浏览器的 X 回复页手动发送。评论优先用 Chrome。竖屏时请求底部 60% 高度，可上拉展开。点下一条时先结束拾句上次启动的评论窗口，再打开新的回复页，未提交的网页编辑会丢失。浏览器对高度和窗口行为的支持可能不同。浏览器之间不共享登录状态，首次使用可能需要登录 X。关闭即可继续浏览。仅打开回复页时记为已打开，未发送可在历史恢复。
- 在评论列表或历史记录中左滑进入「大V」，右滑回到「蓝V交友」，也可以点顶部分栏。点卡片的「跳过」才会跳过本条，底部可以撤销。列表保留最近 24 小时，历史在本机最多保留 7 天，合计最多 1200 条。只有旧链接时按导入时间计。清应用数据会清除本机记录和文件授权。
- 「发帖」里点「连接 Buffer」，选好 X 账号后，点候选稿下的「立即发布」即提交当前文字，不再二次询问。点「手机直发」可以自己写主帖，独立于选稿与倒计时。未连接时保留「交给 Dot」。
- 可选安卓后台提醒采用系统调度，最短检查间隔 15 分钟，可能错过短窗口，仍请留意 Dot 消息。

## 首次连接 Buffer

1. 在「发帖 → 连接 Buffer → 获取密钥」打开 [Buffer 设置](https://publish.buffer.com/settings/api)，创建个人 API 密钥，仅选择 account:read、posts:read、posts:write。请在自己的设备上使用自己的密钥，勿发给聊天助手、写入云盘或放进源码。
2. 回到拾句，再点「连接 Buffer」，把密钥粘贴到手机的输入框并选择 X 账号。密钥由 Android Keystore 中的密钥加密后仅保存在本机，直接请求 Buffer。点账号名可断开连接。如需彻底撤销，请到 Buffer 删除此密钥。
3. 支持纯文字主帖。只在 Buffer 返回 sent 时显示「已发布到 X」。发送中会查一次状态，也可在记录里点「查状态」。结果待核实时先看 Buffer，请勿重复发。最近 50 条直发记录保存在本机。
4. 直发候选稿前，拾句会通过 Google Drive 核实该轮仍在等待并写入本轮跳过指令，读回且确认未过期后才提交 Buffer。未选稿时仍按原定时任务处理。直发失败不会自动补发。请确保任务在超时发布前读取 03 并遵守跳过指令，已提交的排期无法靠修改选择撤回。自由发帖不改变本轮任务。

## 构建与发布

新版包名为 `app.jadepool.shiju.next`，构建环境为 JDK 21、Gradle 8.10.2、Android SDK 35 和 Build Tools 35.0.0。设置 ANDROID_HOME 和 SIGN_KEY。SIGN_KEY 必须指向本机受保护、位于仓库外的 PKCS12 文件，配套口令保存在同路径追加 .pass 的文件里。构建脚本不会生成密钥。私钥和口令不得入库。

1. 更新 AndroidManifest.xml 的 versionCode 和 versionName、设置页版本号及 RELEASE.md，桌面名称固定为「拾句」。
2. 本地执行 `bash release.sh` 构建并签名，检查新版本及签名。运行下方测试，确认变更文件不含个人信息。只提交源码、文档和已签名的 dist/Shiju-Next.apk。dist/Shiju.apk 固定为原有的 1.3.0 包。
3. 将对应提交推送到 main。确认发布时创建并推送与版本匹配的 vX.Y.Z 标签。GitHub Actions 在该标签上核验包名、版本和签名后发布正式版。单独推送源码不会发布。
4. 通过上述最新版链接重新下载，核对 SHA-256 和签名。手机使用同一个地址，验证包名、签名和更高的版本号后才提示安装。

## 同步协议

三个 UTF-8 JSON 文本，示例见 examples。时间为 Unix 毫秒。示例仅用于本机测试，勿上传为真实候选。

- feed.rows 每行依次为字符串形式的帖子 ID、不带 @ 的账号、原文或摘要、回复、备用回复以及元数据。后两项可省。元数据可含 lane、at、blue、likes、replies、views 和来自 pbs.twimg.com/profile_images/ 的 avatar。多批按 ID 合并，最新优先。
- lane 取 friends（蓝V交友）或 creators（大V）。blue 只表示认证状态。缺省时按原帖摘要里的交友关键词归类，其余进大V。旧版本会忽略 lane。对已有 ID 补发 lane 可修正归类，保留本机编辑、换句状态和处理进度。
- posts.rounds 最新在前。每轮 id 必须唯一，换稿换 id。until 为截止时间，items 为候选正文数组，recommend 与 auto 从 1 开始，auto 为 0 表示无自动项。state 支持 open、accepted、scheduled、sent、failed、review、expired、skipped。text 为结果描述或发布正文。
- decision.round 是本轮 id。index 从 1 开始，0 表示跳过整轮，text 为选择后确认的正文，at 为提交时间。带 direct 的 index=0 表示手机接管，directIndex 为所选序号。云端跳过整轮，不自动补发，结果看手机或 Buffer。云端仅处理当前轮的有效决定。文件不能授予发布权限。


## 离线测试

在本目录使用安装了 Playwright 和 Chromium 的 Python 环境执行 python tests/ui.py。测试用模拟接口，不连接真实云盘或 X。样例时间只用于测试，可在运行前将 02 的 until 设为当前毫秒加 300000。
