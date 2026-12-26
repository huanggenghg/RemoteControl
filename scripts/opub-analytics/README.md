# opub.cn 网站流量统计

官网首页和 AutoClick 下载页的第一方访问统计。页面浏览与下载点击由本站自己的小型统计服务接收并存入 SQLite，不引入第三方统计脚本、图片、Cookie 或浏览器指纹。

## 指标口径

- **页面浏览（PV）**：浏览器加载 `/`、`/autoclick/`、`/autoclick/guide/`、`/autoclick/privacy/` 且页面变为可见时记一次。隐藏标签页在切到前台时才记。只接受 `opub.cn` 和 `www.opub.cn` 两个来源的浏览器上报。
- **独立访客（UV）**：对 IP 与浏览器标识做带站点随机密钥的 HMAC-SHA256 后按所选时间范围去重，数据库不保存原始 IP 或原始 User-Agent。共享网络、切换网络会影响去重结果，所以用于观察趋势，不宜当作精确人数。
- **下载次数**：在 AutoClick 相关页面点击 APK 或 ZIP 下载链接时记一次。校验文件（`.txt`）不计入。同一文件 1.5 秒内的连续误触只计一次。它衡量下载链接点击，不代表文件已完整保存到设备。
- **过滤**：客户端脚本上报本身会过滤大量不执行 JavaScript 的扫描器；服务端还忽略短标识、空标识、常见机器人、无头浏览器、命令行和监控客户端。无 JavaScript 的访问不会上报。
- **时间**：全部按北京时间（UTC+8）归日。

> 为什么不用 nginx 原始日志直接统计：现有日志混有大量漏洞扫描、伪造 UA 和旧资源探测。直接按请求行或字节数统计会把扫描器算成访客和下载，因此从统计上线起只使用第一方事件，不导入旧日志。

## 服务器组成

| 位置 | 用途 |
|---|---|
| `/opt/opub-analytics/server.py` | Python 3.6+ 标准库 HTTP 服务，监听 `127.0.0.1:8014` |
| `/opt/opub-analytics/dashboard.html` | 私有看板，由 nginx Basic Auth 保护 |
| `/var/www/dachitech/opub-analytics.js` | 放在官网静态根目录的采集脚本，只做页面浏览和 APK/ZIP 点击上报 |
| `/var/lib/opub-analytics/analytics.sqlite3` | 事件数据库，只保存时间、去向、去标识访客哈希等最小字段 |
| `/var/lib/opub-analytics/secret` | HMAC 密钥，仅 `opub-analytics` 服务用户可读；丢失后新旧访客哈希无法合并 |
| `/etc/systemd/system/opub-analytics.service` | 常驻服务，异常自动重启 |
| `/etc/nginx/snippets/opub-analytics.conf` | 在 `opub.conf` 的 HTTPS server 内 include；暴露公开采集端点与受保护的看板 |
| `/etc/nginx/.htpasswd-opub-analytics` | 管理员用户名与密码哈希 |

看板地址是 `https://opub.cn/opub-analytics/`。管理员账号在服务器 `/root/opub-analytics-admin.txt`（权限 600）；仓库中不保存明文密码。

采集脚本以 `defer` 方式放在官网首页、AutoClick 下载页、使用指南和隐私说明页的 `</body>` 前。隐私说明页另外增加了一段“网站统计说明”，说明统计只涉及网站访问、AutoClick 应用本身不联网；后续更新应用内隐私文本时请保留这段网站专用的说明，避免与看板口径冲突。

数据接口：

- `POST https://opub.cn/opub-analytics/collect`：公开、仅 POST、请求体上限 2 KiB；同源限制和频率限制在 Nginx 与统计服务中执行。
- `GET https://opub.cn/opub-analytics/api/stats?range=today|7d|30d|all`：需要 Basic Auth。
- 仅本机监听：`http://127.0.0.1:8014/healthz`。

## 本地验证

在 `scripts/opub-analytics` 目录执行：

```powershell
python -X utf8 -m unittest discover -s tests -p "test_*.py" -v
node tests/test_analytics.js
```

本地预览看板：

```powershell
python -X utf8 server.py --port 18014 --db ../../.artifacts/opub-analytics/preview.sqlite3 --secret-file ../../.artifacts/opub-analytics/preview-secret --allowed-origins https://opub.cn
```

## 维护

```bash
# 服务状态与日志（ECS 上）
systemctl status opub-analytics
journalctl -u opub-analytics -n 80 --no-pager

# 只重启统计服务，不影响 nginx、授权服务或正常发版
systemctl restart opub-analytics

# 检查 nginx 配置后热加载
nginx -t && systemctl reload nginx

# 备份（先确认数据库备份目录权限为 700）
sqlite3 /var/lib/opub-analytics/analytics.sqlite3 ".backup '/var/backups/opub-site/analytics.sqlite3'"
```

修改采集脚本后，把 [analytics.js](analytics.js) 同步到 `/var/www/dachitech/opub-analytics.js`；修改页面代码后，把 [dashboard.html](dashboard.html) 和 [server.py](server.py) 同步到 `/opt/opub-analytics/` 并重启 `opub-analytics`。

新增 AutoClick 版本时不需要改统计服务：采集脚本接受下载目录下的任意 `.apk`/`.zip` 文件名，看板会自动为未知版本显示“版本 · APK/ZIP 完整包”。如果要统计新的页面路径，需要同时修改 `server.py` 的 `PAGES` 和 `analytics.js` 的路径映射。

更换管理员密码（在 ECS 上执行，不要把密码写入仓库）：

```bash
openssl passwd -apr1
# 把输出写到下面的文件，再热加载 nginx
printf 'opub-admin:%s\n' '<上一步的哈希>' > /etc/nginx/.htpasswd-opub-analytics
chown root:nginx /etc/nginx/.htpasswd-opub-analytics
chmod 640 /etc/nginx/.htpasswd-opub-analytics
nginx -t && systemctl reload nginx
```

## 设计边界

- 这是轻量级统计，不提供实时流、访客画像、跨站归因或广告跟踪。
- 数据库只保留事件，不依赖 nginx 日志轮转；nginx 的 `access_log off` 只影响统计端点，不改变站点访问日志。
- 管理页受 nginx Basic Auth 保护，响应带 `noindex`、`no-store` 与同源限制。采集端点可被脚本调用，因此它不能防止刻意伪造统计；恶意刷量时可直接删除相应时间窗的记录或重新启用新库。
- 若将来迁移服务器，请连同 `/var/lib/opub-analytics/`（数据库和 secret）一起迁移，并保留 nginx 的管理员密码文件；否则历史记录或访客去重会丢失。
