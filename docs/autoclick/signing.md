# AutoClick 正式签名

## 1.0.2 商店版（版本号 4）

2026-12-20 经发布者确认，保留 com.lumostech.autoclick 并切换至新正式签名。1.0.1 和同包名调试版不可直接覆盖安装，卸载前须提示本机任务与截图会丢失。独立内测版不受影响。

当前公开证书和指纹位于 autoclick/release-certificate.pem 与 autoclick/release-certificate.sha256。商店签名 SHA-256 为 46e760b969bd227ae11a71c6def62ca835c77c5a0c33ee9e48276acb72186c28。历史证书另存为 autoclick/release-1.0.1-certificate.pem 和同名 .sha256 文件。

密钥和签名配置保存在发布机用户的 LocalAppData 下 AutoClick-Store-Signing/key 目录，独立备份待完成。后续构建使用该目录的 signing.properties 配置四项 AUTOCLICK 签名环境变量或安全导入本机受忽略的签名配置。禁止覆盖私钥或将其放进市场资料。正式版开启 R8，mapping.txt 按 APK SHA-256 私存于 AutoClick-Store-Signing/mapping 下，未随包分发。

## 1.0.1 历史记录（以下路径和操作为当时状态）

2026-11-11，按发布者要求创建首个正式签名密钥，并通过 Gradle Release 构建及实际 APK 签名验证。后续版本继续沿用该密钥。

| 项目 | 值 |
| --- | --- |
| 格式 | PKCS#12 |
| 算法 | RSA 3072 / SHA256withRSA |
| 别名 | `autoclick` |
| 自签证书名称 | `CN=AutoClick` |
| 有效期截止（UTC） | 2054-03-29 06:52:01 |
| 证书 SHA-256 | `b7bd7c3aec77266ce511bbc126481c3e3e18568255ff1e0ba84dc45ed5108e06` |

公开证书为 `autoclick/release-certificate.pem`，固定指纹为 `autoclick/release-certificate.sha256`。指纹根据 DER 证书计算，与 Android APK 签名校验输出一致。

私钥和密码配置保存在仓库外的私密目录，目录权限 `0700`，文件权限 `0600`。本地构建配置 `autoclick/signing.properties` 已由 Git 忽略。私密备份同时包含密钥库与密码配置，仅由发布者保管；请在当前云环境之外另存备份。公开 APK 分发包只携带公钥证书，不携带私钥或密码配置。

2026-11-13 归档时已复核本环境私密备份的内容、权限及证书对应关系；发布者确认尚未下载到独立设备，外部备份仍待完成。此状态不记为已完成云环境之外的备份。

实际 `autoclick-release.apk` 已通过 SDK 的 APK Signature Scheme v2 校验，唯一证书与上述指纹一致；离线权限、截图能力、备份规则和 16 KiB ZIP 对齐再次通过检查。完整结果见 [.artifacts/autoclick-offline-release/signing-update.json](../../.artifacts/autoclick-offline-release/signing-update.json)。

发布者已确认使用“黄耿 / huanggeng0607@163.com”，并沿用此密钥重建。最终 APK 和 ZIP 已通过完整分发审计，见 [1.0.1 交付记录](release-1.0.1.md)。上方签名更新记录保留的是当时尚缺发布者资料的候选阶段。
