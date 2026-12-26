# Vendor patches（本地 Android 定制补丁）

这些补丁让 `build-tools/sync-vendor.sh` 可以用上游干净的 ZIP 覆盖同步 `KataGo/`、`vulkan-build/clvk/`，同时自动恢复本地 Android 定制，而不是直接丢掉它们。

## 目录与当前基线

| 目录 | 目标 vendor | 生成时对应的上游基线 | 补丁 |
|------|-------------|----------------------|------|
| `katago/` | `KataGo/` | `lightvector/KataGo` `master` `7c2d949c89872bcb040e8ee1189cd3193ee4a3bb`（2026-12-25，含 v1.19.0 之后修复） | `0001-android-jni-and-autotune-recovery.patch` |
| `clvk/` | `vulkan-build/clvk/` | `kpet/clvk` `main` `4e82a06274786c957b15153e88a57f03f9dd9aaa`（2026-12-07） | `0001-android-adreno-compat.patch` |
| `opencl-headers/` | `build-tools/opencl-headers/` | `KhronosGroup/OpenCL-Headers` `main` | 目前没有本地补丁，可不建此目录 |

补丁都是相对上游根目录的标准 unified diff，文件路径带 `a/`、`b/` 前缀，可直接用 `git apply`（脚本在 Git Bash 中做法）或 `patch -p1` 重放。补丁内含新增文件（新文件的 diff 基数为 `/dev/null`），无需额外复制。

## KataGo 补丁内容

`katago/0001-android-jni-and-autotune-recovery.patch`：

- `cpp/android_jni.cpp`（新增）：Android 进程内引擎 JNI 入口（`startEngineInFd` / `isEngineRunning` / `setLogFile`），管理引擎线程、FD 管道与原生日志/崩溃日志；
- `cpp/neuralnet/opencltuning_recovery.cpp` / `.h`（新增）：OpenCL 自动调优崩溃恢复/检查点/从同 GPU 其他模型复制参数/安全默认值标记；
- `cpp/neuralnet/opencltuner.cpp`、`opencltuner.h`：接入恢复钩子与检查点保存逻辑；
- `cpp/neuralnet/openclbackend.cpp`：Android 后端的恢复/复制参数集成；
- `cpp/CMakeLists.txt`：将上述新增源文件加入引擎目标。

## clvk 补丁内容

`clvk/0001-android-adreno-compat.patch`：

- `src/device.cpp`：对 Adreno（Qualcomm）驱动省略显式 `VkDeviceQueueGlobalPriorityCreateInfoKHR`，避免没有 Android 优先级权限时 `vkCreateDevice` 返回 `VK_ERROR_NOT_PERMITTED_EXT` 导致枚举不到任何设备；
- `src/device.hpp`：`m_dev` 默认初始化为 `VK_NULL_HANDLE`，析构时判空再 `vkDestroyDevice`；
- `.github/workflows/build-clvk-android.yml`（新增）：本仓库原有的 clvk Android arm64 构建工作流（保留在 vendor copy 内）。

## 重放 / 同步

```bash
# 在仓库根目录、Git Bash 或 Linux/macOS 中执行
./build-tools/sync-vendor.sh
```

脚本流程：

1. 用 `curl --fail --location --retry ...`（或 `wget`）把三个上游 ZIP 下载到仓库内临时工作目录 `.vendor-sync-work.$$`；
2. 校验 ZIP 完整并完全解压；
3. 按目录内文件名排序，对每个组件依次 `git apply --check` 再 `git apply` 应用这里的所有 `*.patch`；
4. 所有组件（KataGo、clvk、OpenCL-Headers）都下载、解压、打补丁成功后，才把现有目录移到备份并换入新目录；任何一步失败都会保留/回滚现有 vendor，不会出现“先删后下载失败”的半成品。

分支名已修正：KataGo 默认分支是 **`master`**（不是 `main`），clvk 和 OpenCL-Headers 是 **`main`**。

脚本不会自动 `git add` / `git commit`。同步后请检查：

```bash
git status --short -- KataGo vulkan-build/clvk build-tools/opencl-headers
git diff --stat -- KataGo vulkan-build/clvk
```

### 关于被忽略的新文件

KataGo 自带的 `.gitignore` 会忽略它自己在 git 中仍然跟踪的一些测试日志/配置/模型占位文件。同步到超级仓库后，这些**新增**文件可能会被嵌套 `.gitignore` 挡住而不出现在 `git add -A` 中。脚本结束时若检测到这种情况会打印提醒；需要提交同步结果时请执行脚本给出的 `git ls-files ... | xargs -0 git add -f -- ...` 命令。

## 上游更新导致补丁冲突时

由于补丁基于具体上游代码上下文，若上游修改了 KataGo 的 `opencltuner.*`、`openclbackend.cpp`、`CMakeLists.txt` 或 clvk 的 `device.*`，`git apply --check` 可能失败。此时脚本会报错退出，**不会改动现有 vendor 文件**。

处理方式：

1. 在临时目录下载并解压失败的上游版本；
2. 在临时目录按补丁内容手工合并最新上游代码，保留本地定制行为（或参考下方命令重新生成补丁）；
3. 用更新后的代码刷新对应目录下的 `.patch` 文件，提交补丁变更；
4. 重新运行 `./build-tools/sync-vendor.sh`。

### 重新生成补丁（示例）

以上游 `master`/`main` 的干净副本为基线，把合并好本地修改的 vendor 目录内容覆盖进去，然后生成 diff：

```bash
# 示例：KataGo。假设 $SYNC 下已有干净上游 clone（upstream/KataGo-upstream），
# 已把 /path/to/merged/KataGo 的文件覆盖到该 clone 的工作树。
cd "$SYNC/KataGo-upstream"
git add -A
git add -f cpp/android_jni.cpp cpp/neuralnet/opencltuning_recovery.cpp cpp/neuralnet/opencltuning_recovery.h
git diff --cached --binary --full-index HEAD > /path/to/repo/build-tools/vendor-patches/katago/0001-android-jni-and-autotune-recovery.patch
```

实际维护时更推荐保持补丁**小而集中**：上游变化后只需手工解决冲突的几个文件，再更新对应补丁并跑一次同步脚本验证。若需要多个独立补丁，可按 `0001-...patch`、`0002-...patch` 顺序放入同一目录，脚本会按文件名排序依次应用。
