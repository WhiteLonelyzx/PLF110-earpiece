# Changelog

## v1.0.2（2026-11-16）

- 修复抖音播放时听筒一卡一卡。
- 根因：脚本里的 `$$` 被生成工具替换成 `$`，pid 文件写成 `$`，supervisor 误判 daemon 存活，重复启动 daemon；两个 daemon 同时 apply/restore。
- 修复 pid；`supervisor.lock` + `daemon.lock` 单实例锁；启动清理孤儿 daemon；锁校验 `/proc/<pid>/cmdline`。
- 检测粘滞 + 空闲 15 秒保持；稳定时只读不写 mixer，漂移/档位变化才写。
- `diagnose.sh` 进程列表改用 `/proc`，兼容 toybox ps。

## v1.0.1（2026-11-14）

- 修复 ColorOS 15 识别不到媒体播放：`dumpsys audio` 不再输出 `deviceIds/state/usage`；改用 `Phone state` + `Num Active Tracks` + `STREAM_MUSIC` 路由 + `audio_flinger` 兜底。
- 守护改 `setsid` + `oom_score_adj=-1000` + `supervise.sh` 重启 + `boot-completed.sh` 兜底。
- 新增 `diagnose.sh`。

## v1.0.0（2026-11-13）

- 首个版本：设置页开关 + 系统同款听筒音量滑条；扬声器声音镜像到听筒；停止/来电恢复。
