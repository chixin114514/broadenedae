# Broadened AE — NeoForge 1.21.1

同一模组的 NeoForge 目标：**Minecraft 1.21.1 / NeoForge 21.1.250 / Java 21**。

> 依赖 AE2 19.2.17 · 万能样板功能需要 GTCEu 7.0.2 + LDLib 1.0.35.a

## 构建

```bash
./gradlew.bat build
```

产物：`build/libs/Broadened-AE-<version>-neoforge1.21.1.jar`。

`forge-1.20.1/` 与 `neoforge-1.21.1/` 共享同一个 `mod_version`，`build` 会通过 `checkVersionSync` 校验两边一致（单独取出本目录构建时只会警告）。

### 依赖 jar 放置

| 目录 | 放什么 |
|------|--------|
| `libs/` | AE2（`appliedenergistics2-19.2.17.jar`）、GuideMe（`guideme-21.1.19.jar`） |
| `compat-libs/` | GTCEu、LDLib、JEI、ExtendedAE、ExtendedAE+（用于编译期，可从 Modrinth 下载） |

也可以用 `-Pbroadenedae.compatModsDir=<整合包 mods 目录>` 指向真实实例的 mods 目录，省去拷贝：

```bash
./gradlew.bat build -Pbroadenedae.compatModsDir="D:/path/to/instance/mods"
```

`libs/` 与 `compat-libs/` 里的 jar 不会提交到仓库（见 `.gitignore`）。

## 与 Forge 1.20.1 目标的差异

- **没有 GTLCore 兼容**：GTLCore 1.2.3.0 没有 1.21.1 版本，相关样板缓存桥接整体不适用。
- **JEI 稳定概率转移**：AE2 19 不再提供 JEI 转移处理器（只剩 REI/EMI），因此该功能改由注册式 JEI handler 实现，而不是 1.20.1 的 mixin。
- **ExtendedAE+ GT 矩阵上传**：依赖 `extendedae_plus_gtladd`，该附加模组没有 1.21.1 版本，相应钩子不适用。
- 其余特性（万能样板、多主产物、稳定概率配方、长整型下单、终端置顶）与 1.20.1 目标一致。

## 开发运行

`runClient` / `runServer` / `runData` 使用 ModDevGradle 默认运行目录。dev 环境下 FML 不会把 classpath 上的第三方 jar 当作模组加载，需要把要联调的模组 jar 放进对应的 `run/mods/` 目录。
