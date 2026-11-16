package com.plf110.dualaudio;

import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class DuaTileService extends TileService {
    @Override
    public void onStartListening() {
        super.onStartListening();
        update();
    }

    @Override
    public void onClick() {
        int mode = Prefs.get(this, Prefs.MODE, 0);
        int next = (mode == 0) ? 1 : 0;
        Prefs.set(this, Prefs.MODE, next);
        update();
    }

    private void update() {
        Tile t = getQsTile();
        if (t == null) return;
        int mode = Prefs.get(this, Prefs.MODE, 0);
        t.setLabel("听筒增强");
        if (mode == 1) {
            t.setState(Tile.STATE_ACTIVE);
            t.setSubtitle("同时播放");
        } else if (mode == 2) {
            t.setState(Tile.STATE_ACTIVE);
            t.setSubtitle("仅听筒");
        } else {
            t.setState(Tile.STATE_INACTIVE);
            t.setSubtitle("关");
        }
        try {
            t.setIcon(Icon.createWithResource(this, android.R.drawable.ic_lock_silent_mode_off));
        } catch (Throwable ignored) {}
        t.updateTile();
    }
}
