package com.plf110.dualaudio;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

public class MainActivity extends Activity {
    private Switch swEnable, swSolo, swFollow;
    private SeekBar sbLevel, sbRatio;
    private TextView tvLevel, tvRatio, tvStatus, tvHint;
    private boolean binding = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        buildUi();
        load();
    }

    private int dp(int v) { return (int)(getResources().getDisplayMetrics().density * v + 0.5f); }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, dp(6), 0, dp(6));
        return t;
    }

    private void buildUi() {
        int fg = 0xff202124;
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(24));
        sv.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = text("听筒增强", 26, fg);
        root.addView(title);
        tvStatus = text("", 15, 0xff1a73e8);
        root.addView(tvStatus);

        tvHint = text("开启后，扬声器正在播放的声音会同步送到听筒（听筒只是镜像扬声器的信号，不会被注册成第二个扬声器）。\n\n注意：听筒音质和功率有限，建议媒体音量不要长期拉满。", 13, 0xff5f6368);
        root.addView(tvHint);

        swEnable = new Switch(this);
        swEnable.setText("听筒与扬声器同时播放");
        swEnable.setTextSize(16);
        root.addView(swEnable);

        swSolo = new Switch(this);
        swSolo.setText("仅听筒（关闭扬声器）");
        swSolo.setTextSize(16);
        root.addView(swSolo);

        tvLevel = text("听筒音量：10 / 18", 15, fg);
        root.addView(tvLevel);
        sbLevel = new SeekBar(this);
        sbLevel.setMax(18);
        root.addView(sbLevel);

        swFollow = new Switch(this);
        swFollow.setText("跟随媒体音量");
        swFollow.setTextSize(16);
        root.addView(swFollow);

        tvRatio = text("跟随比例：60%", 15, fg);
        root.addView(tvRatio);
        sbRatio = new SeekBar(this);
        sbRatio.setMax(195); // 5..200
        root.addView(sbRatio);

        Button refresh = new Button(this);
        refresh.setText("刷新状态");
        root.addView(refresh);
        Button reset = new Button(this);
        reset.setText("恢复原始设置（关闭并还原）");
        root.addView(reset);

        setContentView(sv);

        swEnable.setOnCheckedChangeListener(new EnableListener(this));
        swSolo.setOnCheckedChangeListener(new SoloListener(this));
        swFollow.setOnCheckedChangeListener(new FollowListener(this));
        sbLevel.setOnSeekBarChangeListener(new LevelListener(this));
        sbRatio.setOnSeekBarChangeListener(new RatioListener(this));
        refresh.setOnClickListener(new RefreshListener(this));
        reset.setOnClickListener(new ResetListener(this));
    }

    static class EnableListener implements CompoundButton.OnCheckedChangeListener {
        final MainActivity a;
        EnableListener(MainActivity a) { this.a = a; }
        public void onCheckedChanged(CompoundButton v, boolean checked) {
            if (a.binding) return;
            Prefs.set(a, Prefs.MODE, checked ? 1 : 0);
            a.load();
        }
    }
    static class SoloListener implements CompoundButton.OnCheckedChangeListener {
        final MainActivity a;
        SoloListener(MainActivity a) { this.a = a; }
        public void onCheckedChanged(CompoundButton v, boolean checked) {
            if (a.binding) return;
            Prefs.set(a, Prefs.MODE, checked ? 2 : 1);
            a.load();
        }
    }
    static class FollowListener implements CompoundButton.OnCheckedChangeListener {
        final MainActivity a;
        FollowListener(MainActivity a) { this.a = a; }
        public void onCheckedChanged(CompoundButton v, boolean checked) {
            if (a.binding) return;
            Prefs.set(a, Prefs.FOLLOW, checked ? 1 : 0);
            a.load();
        }
    }
    static class LevelListener implements SeekBar.OnSeekBarChangeListener {
        final MainActivity a;
        LevelListener(MainActivity a) { this.a = a; }
        public void onProgressChanged(SeekBar s, int value, boolean fromUser) {
            a.tvLevel.setText("听筒音量：" + value + " / 18");
            if (!a.binding && fromUser) {
                Prefs.set(a, Prefs.LEVEL, value);
                Prefs.set(a, Prefs.FOLLOW, 0);
            }
        }
        public void onStartTrackingTouch(SeekBar s) {}
        public void onStopTrackingTouch(SeekBar s) { a.load(); }
    }
    static class RatioListener implements SeekBar.OnSeekBarChangeListener {
        final MainActivity a;
        RatioListener(MainActivity a) { this.a = a; }
        public void onProgressChanged(SeekBar s, int value, boolean fromUser) {
            int pct = value + 5;
            a.tvRatio.setText("跟随比例：" + pct + "%");
            if (!a.binding && fromUser) Prefs.set(a, Prefs.RATIO, pct);
        }
        public void onStartTrackingTouch(SeekBar s) {}
        public void onStopTrackingTouch(SeekBar s) { a.load(); }
    }
    static class RefreshListener implements View.OnClickListener {
        final MainActivity a;
        RefreshListener(MainActivity a) { this.a = a; }
        public void onClick(View v) { a.load(); }
    }
    static class ResetListener implements View.OnClickListener {
        final MainActivity a;
        ResetListener(MainActivity a) { this.a = a; }
        public void onClick(View v) {
            Prefs.set(a, Prefs.MODE, 0);
            Prefs.set(a, Prefs.LEVEL, 10);
            Prefs.set(a, Prefs.FOLLOW, 0);
            Prefs.set(a, Prefs.RATIO, 60);
            a.load();
        }
    }

    private void load() {
        binding = true;
        int mode = Prefs.get(this, Prefs.MODE, 0);
        int level = Prefs.get(this, Prefs.LEVEL, 10);
        int follow = Prefs.get(this, Prefs.FOLLOW, 0);
        int ratio = Prefs.get(this, Prefs.RATIO, 60);
        if (level < 0) level = 0;
        if (level > 18) level = 18;
        if (ratio < 5) ratio = 5;
        if (ratio > 200) ratio = 200;

        swEnable.setChecked(mode != 0);
        swSolo.setChecked(mode == 2);
        swFollow.setChecked(follow == 1);
        sbLevel.setProgress(level);
        sbRatio.setProgress(ratio - 5);
        tvLevel.setText("听筒音量：" + level + " / 18" + (follow == 1 ? "（当前跟随媒体音量）" : "（手动）"));
        tvRatio.setText("跟随比例：" + ratio + "%");
        tvStatus.setText("当前： " + Prefs.modeName(mode) + "   听筒音量 " + level + "/18   跟随 " + (follow == 1 ? "开" : "关") + " " + ratio + "%");
        sbLevel.setEnabled(follow == 0 && mode != 0);
        sbRatio.setEnabled(follow == 1);
        binding = false;
    }
}
