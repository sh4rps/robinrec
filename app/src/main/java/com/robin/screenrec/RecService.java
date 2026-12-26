package com.robin.screenrec;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

public class RecService extends Service {
    static final String A_START = "com.robin.screenrec.START";
    static final String A_STOP = "com.robin.screenrec.STOP";
    static final String A_STATE = "com.robin.screenrec.STATE";
    static final int IDLE = 0, REC = 1;
    static volatile int state = IDLE;
    private static final String CH = "rec";

    private final Handler main = new Handler(Looper.getMainLooper());
    private MediaProjection mp;
    private Recorder rec;
    private Cfg cfg;
    private boolean busy;
    private MediaProjection.Callback pcb;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        String a = i == null ? null : i.getAction();
        if (A_START.equals(a)) start(i);
        else if (A_STOP.equals(a)) stopRec();
        else if (state == IDLE) stopSelf();
        return START_NOT_STICKY;
    }

    private void setState(int s) {
        state = s;
        sendBroadcast(new Intent(A_STATE).setPackage(getPackageName()));
    }

    private void start(Intent i) {
        if (state != IDLE || busy) return;
        cfg = Cfg.load(this);
        busy = true;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(CH, "Recording", NotificationManager.IMPORTANCE_LOW));
        }
        int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
        if (Build.VERSION.SDK_INT >= 30 && cfg.mic) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        try {
            startForeground(1, note("Starting...", false), type);
        } catch (Throwable t) {
            toast("Cannot start recording service: " + t.getMessage());
            busy = false; stopSelf(); return;
        }
        MediaProjectionManager pm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        try {
            mp = pm.getMediaProjection(i.getIntExtra("code", 0), i.getParcelableExtra("data"));
            pcb = new MediaProjection.Callback() {
                @Override public void onStop() { main.post(new Runnable() { public void run() { stopRec(); } }); }
            };
            mp.registerCallback(pcb, main);
        } catch (Throwable t) {
            toast("Screen capture permission failed: " + t.getMessage());
            busy = false; finishService(); return;
        }
        begin();
    }

    private void begin() {
        new Thread(new Runnable() {
            public void run() {
                final Recorder r = new Recorder(RecService.this, cfg, mp);
                try { r.start(); }
                catch (final Throwable t) {
                    main.post(new Runnable() { public void run() {
                        toast("Recording failed: " + t.getMessage());
                        finishService();
                    } });
                    return;
                }
                main.post(new Runnable() { public void run() {
                    if (!busy) { new Thread(new Runnable() { public void run() { r.stop(); } }).start(); return; }
                    rec = r;
                    setState(REC);
                    notify1(note(r.summary, true));
                    for (String w : r.warnings) toast(w);
                } });
            }
        }, "rc-start").start();
    }

    private void stopRec() {
        if (state == IDLE && !busy) { finishService(); return; }
        if (rec == null) { finishService(); return; }
        final Recorder r = rec;
        rec = null;
        notify1(note("Saving...", false));
        new Thread(new Runnable() {
            public void run() {
                final Out o = r.stop();
                main.post(new Runnable() { public void run() {
                    if (o != null) {
                        toast("Saved: " + o.name);
                        saved(o);
                    } else {
                        toast("Nothing was recorded");
                    }
                    finishService();
                } });
            }
        }, "rc-stop").start();
    }

    private void saved(Out o) {
        try {
            Intent v = new Intent(Intent.ACTION_VIEW).setDataAndType(o.uri, "video/mp4")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pi = PendingIntent.getActivity(this, 5, v, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification n = new Notification.Builder(this, CH).setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle("Recording saved").setContentText(o.name).setContentIntent(pi).setAutoCancel(true).build();
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(2, n);
        } catch (Throwable ignore) { }
    }

    private void finishService() {
        main.removeCallbacksAndMessages(null);
        try { if (mp != null) { if (pcb != null) mp.unregisterCallback(pcb); mp.stop(); } } catch (Throwable ignore) { }
        mp = null; rec = null; busy = false;
        setState(IDLE);
        try { stopForeground(STOP_FOREGROUND_REMOVE); } catch (Throwable ignore) { }
        stopSelf();
    }

    @Override public void onDestroy() {
        if (rec != null) { try { rec.stop(); } catch (Throwable ignore) { } rec = null; }
        state = IDLE;
        super.onDestroy();
    }

    private void toast(String s) { Toast.makeText(getApplicationContext(), s, Toast.LENGTH_LONG).show(); }

    private void notify1(Notification n) {
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(1, n);
    }

    private Notification note(String text, boolean chrono) {
        Notification.Builder b = new Notification.Builder(this, CH)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Robin Rec")
                .setContentText(text)
                .setOngoing(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        if (chrono) {
            b.setUsesChronometer(true).setWhen(System.currentTimeMillis());
        }
        b.addAction(new Notification.Action.Builder((android.graphics.drawable.Icon) null, "Stop",
                PendingIntent.getService(this, 3, new Intent(this, RecService.class).setAction(A_STOP), PendingIntent.FLAG_IMMUTABLE)).build());
        return b.build();
    }
}
