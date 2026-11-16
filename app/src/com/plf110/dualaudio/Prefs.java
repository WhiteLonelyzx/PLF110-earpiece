package com.plf110.dualaudio;

import android.content.Context;
import android.provider.Settings;

/** 设置键的唯一入口：桌面 App、快捷开关、设置页 Hook 都写这几个键。 */
public final class Prefs {
    public static final String MODE = "plf110_dua_mode";      // 0 off, 1 dual, 2 earpiece-only
    public static final String LEVEL = "plf110_dua_level";    // 0..18
    public static final String FOLLOW = "plf110_dua_follow";  // 0/1
    public static final String RATIO = "plf110_dua_ratio";    // 5..200 %

    private Prefs() {}

    public static int get(Context c, String key, int def) {
        try {
            return Settings.Global.getInt(c.getContentResolver(), key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    public static boolean set(Context c, String key, int value) {
        try {
            Settings.Global.putInt(c.getContentResolver(), key, value);
            return true;
        } catch (Throwable ignored) {
        }
        try {
            Runtime.getRuntime().exec(new String[]{"su", "-c", "settings put global " + key + " " + value});
            return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static String modeName(int mode) {
        if (mode == 1) return "扬声器 + 听筒";
        if (mode == 2) return "仅听筒（扬声器静音）";
        return "关闭";
    }
}
