package com.plf110.dualaudio;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Bundle;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** 设置 > 声音与振动：听筒与扬声器同时播放（单个开关）+ 听筒音量 + 跟随媒体音量。 */
public class Hook implements IXposedHookLoadPackage {
    static final String TAG = "PLF110Dua";
    static final String FRAG = "com.oplus.settings.feature.sound.SoundSettingsFragment";

    static ClassLoader sCL;
    static Context sCtx;
    static Object sScreen, sEnable, sLevel, sFollow, sMore;
    static boolean sLevelIsVolume = false;
    static boolean sBindingVolume = false;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (!"com.android.settings".equals(lp.packageName)) return;
        sCL = lp.classLoader;
        XposedBridge.log(TAG + ": loaded");
        try {
            XposedHelpers.findAndHookMethod(FRAG, sCL, "onCreate", Bundle.class, new OnCreateHook());
            XposedHelpers.findAndHookMethod(FRAG, sCL, "onResume", new OnResumeHook());
            XposedBridge.log(TAG + ": hooks installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook failed: " + t);
        }
    }

    static class OnCreateHook extends XC_MethodHook {
        @Override protected void afterHookedMethod(MethodHookParam p) {
            try { attach(p.thisObject); } catch (Throwable t) { XposedBridge.log(TAG + " attach: " + t); }
        }
    }
    static class OnResumeHook extends XC_MethodHook {
        @Override protected void afterHookedMethod(MethodHookParam p) {
            try { attach(p.thisObject); refresh(); } catch (Throwable t) { XposedBridge.log(TAG + " resume: " + t); }
        }
    }

    static Object newPref(String cls, Context ctx) {
        try {
            Class<?> c = XposedHelpers.findClass(cls, sCL);
            try { return c.getConstructor(Context.class).newInstance(ctx); } catch (Throwable ignored) {}
            try { return c.getConstructor(Context.class, android.util.AttributeSet.class).newInstance(ctx, null); } catch (Throwable ignored) {}
        } catch (Throwable t) {
            XposedBridge.log(TAG + " newPref " + cls + ": " + t);
        }
        return null;
    }

    static Object addCategory(Object screen, Context ctx, String title, String key) {
        Object cat = newPref("androidx.preference.PreferenceCategory", ctx);
        if (cat == null) return null;
        try { XposedHelpers.callMethod(cat, "setTitle", title); } catch (Throwable ignored) {}
        try { XposedHelpers.callMethod(cat, "setKey", key); } catch (Throwable ignored) {}
        XposedHelpers.callMethod(screen, "addPreference", cat);
        return cat;
    }

    static Object findParentOfTitle(Object group, String title, int depth) {
        if (group == null || depth > 4) return null;
        int n = 0;
        try { n = ((Integer) XposedHelpers.callMethod(group, "getPreferenceCount")).intValue(); } catch (Throwable ignored) { return null; }
        for (int i = 0; i < n; i++) {
            Object p = null;
            try { p = XposedHelpers.callMethod(group, "getPreference", Integer.valueOf(i)); } catch (Throwable ignored) { continue; }
            if (p == null) continue;
            try {
                Object t = XposedHelpers.callMethod(p, "getTitle");
                if (t != null && title.equals(String.valueOf(t))) {
                    try { return XposedHelpers.callMethod(p, "getParent"); } catch (Throwable ignored) { return group; }
                }
            } catch (Throwable ignored) {}
            try {
                Object r = findParentOfTitle(p, title, depth + 1);
                if (r != null) return r;
            } catch (Throwable ignored) {}
        }
        return null;
    }

    static void attach(Object fragment) {
        Object screen = XposedHelpers.callMethod(fragment, "getPreferenceScreen");
        if (screen == null) return;
        sScreen = screen;
        Object existing = XposedHelpers.callMethod(screen, "findPreference", "plf110_dua_enable");
        if (existing != null) {
            sEnable = existing;
            sLevel = XposedHelpers.callMethod(screen, "findPreference", "plf110_dua_level");
            sFollow = XposedHelpers.callMethod(screen, "findPreference", "plf110_dua_follow");
            sMore = XposedHelpers.callMethod(screen, "findPreference", "plf110_dua_more");
            refresh();
            return;
        }
        Context ctx = null;
        try { ctx = (Context) XposedHelpers.callMethod(fragment, "getContext"); } catch (Throwable ignored) {}
        if (ctx == null) return;
        sCtx = ctx;

        // 清理上一次 attach 留下的分类，避免重复
        for (String key : new String[]{"plf110_dua_cat", "plf110_dua_cat_level", "plf110_dua_cat_follow", "plf110_dua_cat_more"}) {
            try {
                Object old = XposedHelpers.callMethod(screen, "findPreference", key);
                if (old != null) XposedHelpers.callMethod(screen, "removePreference", old);
            } catch (Throwable ignored) {}
        }

        // 第一张卡：同时播放开关
        Object cat = addCategory(screen, ctx, "听筒增强（PLF110）", "plf110_dua_cat");
        if (cat == null) return;
        sEnable = newPref("androidx.preference.SwitchPreferenceCompat", ctx);
        if (sEnable == null) sEnable = newPref("androidx.preference.SwitchPreference", ctx);
        if (sEnable != null) {
            XposedHelpers.callMethod(sEnable, "setKey", "plf110_dua_enable");
            XposedHelpers.callMethod(sEnable, "setTitle", "听筒与扬声器同时播放");
            XposedHelpers.callMethod(sEnable, "setSummary", "把扬声器正在播放的声音镜像到听筒（不是把听筒当成第二个扬声器）");
            try { XposedHelpers.callMethod(sEnable, "setPersistent", Boolean.FALSE); } catch (Throwable ignored) {}
            XposedHelpers.callMethod(cat, "addPreference", sEnable);
            listenChange(sEnable, "enable");
        }

        // 听筒音量：照抄“媒体/小布”那一行（SettingsVolumeSeekBarPreference），放在开关下面
        sLevel = installVolumeRow(ctx, cat);
        if (sLevel == null) {
            sLevel = newPref("androidx.preference.SeekBarPreference", ctx);
            if (sLevel != null) {
                XposedHelpers.callMethod(sLevel, "setKey", "plf110_dua_level");
                XposedHelpers.callMethod(sLevel, "setTitle", "听筒音量");
                XposedHelpers.callMethod(sLevel, "setMin", Integer.valueOf(0));
                XposedHelpers.callMethod(sLevel, "setMax", Integer.valueOf(18));
                try { XposedHelpers.callMethod(sLevel, "setShowSeekBarValue", Boolean.TRUE); } catch (Throwable ignored) {}
                try { XposedHelpers.callMethod(sLevel, "setIconSpaceReserved", Boolean.FALSE); } catch (Throwable ignored) {}
                XposedHelpers.callMethod(cat, "addPreference", sLevel);
                listenChange(sLevel, "level");
            }
        }

        // 跟随媒体音量：单独一张卡，和免打扰/更多设置隔开
        Object catFollow = addCategory(screen, ctx, "", "plf110_dua_cat_follow");
        sFollow = newPref("androidx.preference.SwitchPreferenceCompat", ctx);
        if (sFollow == null) sFollow = newPref("androidx.preference.SwitchPreference", ctx);
        if (sFollow != null && catFollow != null) {
            XposedHelpers.callMethod(sFollow, "setKey", "plf110_dua_follow");
            XposedHelpers.callMethod(sFollow, "setTitle", "跟随媒体音量");
            XposedHelpers.callMethod(sFollow, "setSummary", "按媒体音量比例自动调整听筒音量（听筒比设定值低 1 档，扬声器略高）");
            try { XposedHelpers.callMethod(sFollow, "setPersistent", Boolean.FALSE); } catch (Throwable ignored) {}
            XposedHelpers.callMethod(catFollow, "addPreference", sFollow);
            listenChange(sFollow, "follow");
        }

        // 更多设置：单独一张卡
        Object catMore = addCategory(screen, ctx, "", "plf110_dua_cat_more");
        sMore = newPref("androidx.preference.Preference", ctx);
        if (sMore != null && catMore != null) {
            XposedHelpers.callMethod(sMore, "setKey", "plf110_dua_more");
            XposedHelpers.callMethod(sMore, "setTitle", "更多设置（跟随比例 / 快捷开关）");
            XposedHelpers.callMethod(sMore, "setSummary", "打开 App 调整跟随比例，或把开关放到下拉快捷栏");
            XposedHelpers.callMethod(catMore, "addPreference", sMore);
            listenClick(sMore);
        }

        refresh();
        XposedBridge.log(TAG + ": UI added");
    }

    static int callVolumeMax(Context ctx) {
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            int m = am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL);
            if (m > 0) return m;
        } catch (Throwable ignored) {}
        return 7;
    }

    static Object installVolumeRow(Context ctx, Object cat) {
        Object p = newPref("com.oplus.settings.widget.preference.SettingsVolumeSeekBarPreference", ctx);
        if (p == null) return null;
        try {
            XposedHelpers.callMethod(p, "setKey", "plf110_dua_level");
            XposedHelpers.callMethod(p, "setTitle", "听筒音量");
            try { XposedHelpers.callMethod(p, "setPersistent", Boolean.FALSE); } catch (Throwable ignored) {}
            try {
                XposedHelpers.callMethod(p, "setStream", Integer.valueOf(AudioManager.STREAM_VOICE_CALL));
            } catch (Throwable t) {
                try { XposedHelpers.setIntField(p, "mStream", AudioManager.STREAM_VOICE_CALL); } catch (Throwable ignored) {}
            }
            Class<?> iface = null;
            for (String name : new String[]{
                    "com.android.settings.notification.VolumeSeekBarPreference$Callback",
                    "com.android.settings.widget.VolumeSeekBarPreference$Callback"}) {
                try { iface = XposedHelpers.findClass(name, sCL); break; } catch (Throwable ignored) {}
            }
            if (iface != null) {
                Object proxy = Proxy.newProxyInstance(iface.getClassLoader(), new Class<?>[]{iface}, new VolumeCallbackHandler(ctx));
                try { XposedHelpers.callMethod(p, "setCallback", proxy); }
                catch (Throwable t) { try { XposedHelpers.setObjectField(p, "mCallback", proxy); } catch (Throwable ignored) {} }
            }
            XposedHelpers.callMethod(cat, "addPreference", p);
            sLevelIsVolume = true;
            XposedBridge.log(TAG + ": volume row installed");
            return p;
        } catch (Throwable t) {
            XposedBridge.log(TAG + " volume row failed: " + t);
            return null;
        }
    }

    static class VolumeCallbackHandler implements InvocationHandler {
        final Context ctx;
        VolumeCallbackHandler(Context c) { ctx = c; }
        public Object invoke(Object proxy, Method method, Object[] args) {
            if (!"onStreamValueChanged".equals(method.getName()) || args == null || args.length < 2) return null;
            if (sBindingVolume) return null;
            try {
                int value = ((Integer) args[1]).intValue();
                int max = callVolumeMax(ctx);
                int level = Math.round(value * 18.0f / max);
                if (level < 0) level = 0;
                if (level > 18) level = 18;
                Prefs.set(ctx, Prefs.LEVEL, level);
                Prefs.set(ctx, Prefs.FOLLOW, 0);
                refresh();
            } catch (Throwable t) {
                XposedBridge.log(TAG + " volume callback: " + t);
            }
            return null;
        }
    }

    static void listenChange(Object pref, final String kind) {
        try {
            Class<?> iface = XposedHelpers.findClass("androidx.preference.Preference$OnPreferenceChangeListener", sCL);
            Object proxy = Proxy.newProxyInstance(iface.getClassLoader(), new Class<?>[]{iface}, new ChangeHandler(kind));
            XposedHelpers.callMethod(pref, "setOnPreferenceChangeListener", proxy);
        } catch (Throwable t) {
            XposedBridge.log(TAG + " listen " + kind + ": " + t);
        }
    }

    static class ChangeHandler implements InvocationHandler {
        final String kind;
        ChangeHandler(String k) { kind = k; }
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (!"onPreferenceChange".equals(method.getName()) || args == null || args.length < 2) return null;
            Object pref = args[0];
            Object val = args[1];
            Context ctx = sCtx;
            if (ctx == null) {
                try { ctx = (Context) XposedHelpers.callMethod(pref, "getContext"); } catch (Throwable ignored) {}
            }
            if (ctx == null) return Boolean.TRUE;
            if ("enable".equals(kind)) {
                boolean on = val instanceof Boolean && ((Boolean) val).booleanValue();
                Prefs.set(ctx, Prefs.MODE, on ? 1 : 0);
            } else if ("follow".equals(kind)) {
                boolean on = val instanceof Boolean && ((Boolean) val).booleanValue();
                Prefs.set(ctx, Prefs.FOLLOW, on ? 1 : 0);
            } else if ("level".equals(kind)) {
                int v = (val instanceof Integer) ? ((Integer) val).intValue() : 10;
                Prefs.set(ctx, Prefs.LEVEL, v);
                Prefs.set(ctx, Prefs.FOLLOW, 0);
            }
            refresh();
            return Boolean.TRUE;
        }
    }

    static void listenClick(Object pref) {
        try {
            Class<?> iface = XposedHelpers.findClass("androidx.preference.Preference$OnPreferenceClickListener", sCL);
            Object proxy = Proxy.newProxyInstance(iface.getClassLoader(), new Class<?>[]{iface}, new ClickHandler());
            XposedHelpers.callMethod(pref, "setOnPreferenceClickListener", proxy);
        } catch (Throwable t) {
            XposedBridge.log(TAG + " listenClick: " + t);
        }
    }

    static class ClickHandler implements InvocationHandler {
        public Object invoke(Object proxy, Method method, Object[] args) {
            if (!"onPreferenceClick".equals(method.getName())) return null;
            try {
                Intent i = new Intent();
                i.setClassName("com.plf110.dualaudio", "com.plf110.dualaudio.MainActivity");
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                sCtx.startActivity(i);
            } catch (Throwable t) {
                XposedBridge.log(TAG + " open app: " + t);
            }
            return Boolean.TRUE;
        }
    }

    static void refresh() {
        if (sCtx == null) return;
        int mode = Prefs.get(sCtx, Prefs.MODE, 0);
        int level = Prefs.get(sCtx, Prefs.LEVEL, 10);
        int follow = Prefs.get(sCtx, Prefs.FOLLOW, 0);
        int ratio = Prefs.get(sCtx, Prefs.RATIO, 60);
        if (level < 0) level = 0;
        if (level > 18) level = 18;
        try {
            if (sEnable != null) XposedHelpers.callMethod(sEnable, "setChecked", Boolean.valueOf(mode != 0));
            if (sFollow != null) XposedHelpers.callMethod(sFollow, "setChecked", Boolean.valueOf(follow == 1));
            if (sLevel != null) {
                if (sLevelIsVolume) {
                    sBindingVolume = true;
                    try {
                        int max = callVolumeMax(sCtx);
                        int sv = Math.round(level * max / 18.0f);
                        XposedHelpers.callMethod(sLevel, "setSeekProgress", Integer.valueOf(sv));
                    } catch (Throwable ignored) {}
                    sBindingVolume = false;
                    try { XposedHelpers.callMethod(sLevel, "setSummary", ""); } catch (Throwable ignored) {}
                } else {
                    XposedHelpers.callMethod(sLevel, "setValue", Integer.valueOf(level));
                    XposedHelpers.callMethod(sLevel, "setSummary", "");
                }
                XposedHelpers.callMethod(sLevel, "setEnabled", Boolean.valueOf(follow == 0 && mode != 0));
            }
            if (sMore != null) {
                XposedHelpers.callMethod(sMore, "setSummary",
                        "当前：" + Prefs.modeName(mode) + " · 听筒 " + level + "/18 · 跟随 " + ratio + "%");
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + " refresh: " + t);
        }
    }
}
