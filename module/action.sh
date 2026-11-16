#!/system/bin/sh
# 模块卡片“执行”按钮：切换 开/关
MODDIR=${0%/*}
sh "$MODDIR/bin/dualaudio" toggle
sleep 1
sh "$MODDIR/bin/dualaudio" status
