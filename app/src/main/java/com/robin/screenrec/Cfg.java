package com.robin.screenrec;

import android.content.Context;
import android.content.SharedPreferences;

final class Cfg {
    static final int[] RES = {720, 1080, 1440, 2160};
    static final int[] FPS = {30, 60};
    static final int[] BR = {4, 8, 12, 20};

    int res = 1;
    int fps = 1;
    int br = 2;
    boolean mic = true;
    boolean internal = true;
    boolean expVoice = true;
    int micSrc = 0;
    int orient = 2;
    int countdown = 0;
    int gainMic = 100;
    int gainInt = 100;

    static Cfg load(Context c) {
        Cfg cfg = new Cfg();
        SharedPreferences sp = sp(c);
        cfg.res = sp.getInt("res", 1);
        cfg.fps = sp.getInt("fps", 1);
        cfg.br = sp.getInt("br", 2);
        cfg.mic = sp.getBoolean("mic", true);
        cfg.internal = sp.getBoolean("internal", true);
        cfg.expVoice = sp.getBoolean("expVoice", true);
        cfg.gainMic = sp.getInt("gainMic", 100);
        cfg.gainInt = sp.getInt("gainInt", 100);
        return cfg;
    }

    static void save(Context c, Cfg cfg) {
        sp(c).edit()
            .putInt("res", cfg.res).putInt("fps", cfg.fps).putInt("br", cfg.br)
            .putBoolean("mic", cfg.mic).putBoolean("internal", cfg.internal)
            .putBoolean("expVoice", cfg.expVoice)
            .putInt("gainMic", cfg.gainMic).putInt("gainInt", cfg.gainInt)
            .apply();
    }

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("robinrec", Context.MODE_PRIVATE);
    }
}
