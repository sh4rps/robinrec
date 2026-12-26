package com.robin.screenrec;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class Out {
    final Context ctx;
    final Uri uri;
    final ParcelFileDescriptor pfd;
    final String name;
    String note;

    Out(Context c, Uri u, ParcelFileDescriptor p, String n) {
        this.ctx = c; this.uri = u; this.pfd = p; this.name = n;
    }

    static Out open(Context ctx, Cfg cfg) throws Exception {
        String name = "RobinRec_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".mp4";
        ContentValues cv = new ContentValues();
        cv.put(MediaStore.Video.Media.DISPLAY_NAME, name);
        cv.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        if (Build.VERSION.SDK_INT >= 29) {
            cv.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/RobinRec");
            cv.put(MediaStore.Video.Media.IS_PENDING, 1);
        }
        Uri uri = ctx.getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv);
        if (uri == null) throw new Exception("Could not create output file");
        ParcelFileDescriptor pfd = ctx.getContentResolver().openFileDescriptor(uri, "w");
        if (pfd == null) throw new Exception("Could not open output file");
        return new Out(ctx, uri, pfd, name);
    }

    void finish(boolean ok) {
        if (Build.VERSION.SDK_INT >= 29) {
            if (ok) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Video.Media.IS_PENDING, 0);
                try { ctx.getContentResolver().update(uri, cv, null, null); } catch (Exception ignored) {}
            } else {
                try { ctx.getContentResolver().delete(uri, null, null); } catch (Exception ignored) {}
            }
        }
        try { pfd.close(); } catch (Exception ignored) {}
    }
}
