## 下载

两个下载源，任选其一：

- **GitHub**：https://github.com/WhiteLonelyzx/PLF110-earpiece/releases
- **备用（自建）**：https://lonixbox.xyz/mods/root/plf110-earpiece/

> 两处内容一致；GitHub 打不开时走备用。

# PLF110 听筒增强

> 一加 Ace 5 竞速版 PLF110 / PLK110 的听筒增强：把扬声器正在播放的声音**镜像**到听筒。
> 不是双扬声器，也不是把听筒注册成第二个音频设备。

作者：**Lonix（酷安）**  
适用：PLF110 / PLK110，MT6989，ColorOS 15 / 17  
环境：KernelSU / SukiSU / Magisk + LSPosed

## 功能

- 设置 → 声音与振动 →「听筒增强（PLF110）」
- 一个总开关：听筒与扬声器同时播放
- 听筒音量：0–18，系统同款粗蓝色滑条
- 跟随媒体音量：默认 80%
- App / 快捷开关：比例、仅听筒、恢复
- 媒体从扬声器播放时生效；停止/来电/耳机/蓝牙自动恢复

## v1.0.2

修复抖音播放时听筒一卡一卡：

- 脚本里的 `$$` 被生成工具替换成 `$`，pid 文件写坏，supervisor 误判，重复启动 daemon；
- 两个 daemon 同时 apply/restore，听筒反复开关；
- 修复 pid；supervisor/daemon 单实例锁；启动清理孤儿 daemon；
- 检测粘滞 + 空闲 15 秒保持；稳定时只读不写 mixer，漂移才重写。

同时保留 v1.0.1 的 ColorOS 15 探测修复和守护加固。

## 安装

1. 管理器刷 `PLF110-听筒增强-v1.0.2.zip`，重启。
2. 安装 `PLF110-听筒增强-v1.0.0.apk`。
3. LSPosed 启用「听筒增强」，作用域只勾 `com.android.settings`，重启。
4. 设置 → 声音与振动 → 打开「听筒与扬声器同时播放」。

下载区：https://lonixbox.xyz/mods/root/plf110-earpiece/

## 源码结构

```
module/   模块脚本 + kctl（aarch64）
app/      LSPosed 设置页 Hook / App / 快捷开关
docs/     安装、使用、原理、常见问题、更新、诊断
```

`module/src/kctl.c` 是静态 aarch64 ALSA kctl 工具源码。

## 验证

本机 ColorOS 17：单 supervisor + 单 daemon；播放 10 秒 apply/reassert 计数不增长；
杀掉 daemon 后 20 秒内重启；第二个 supervisor 被锁拒绝。ColorOS 15 需机友复验。

## 免责声明

刷机有风险，先备份。只适配 PLF110/PLK110 + ColorOS 15/17。
源码随附便于审计与构建；禁止倒卖，转载请注明 Lonix（酷安）。
