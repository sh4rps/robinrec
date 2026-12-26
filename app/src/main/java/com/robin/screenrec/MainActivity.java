package com.robin.screenrec;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.Settings;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final int REQ_CAPTURE = 1001;
    private TextView status;
    private Button recBtn;
    private CheckBox cbMic, cbInt;
    private Spinner spRes;
    private ListView list;
    private Cfg cfg;
    private MediaProjectionManager mpm;
    private final List<String> recNames = new ArrayList<>();
    private final List<Uri> recUris = new ArrayList<>();
    private ArrayAdapter<String> adapter;

    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            refreshState();
            loadRecordings();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        cfg = Cfg.load(this);
        mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);

        status = findViewById(R.id.status);
        recBtn = findViewById(R.id.recBtn);
        cbMic = findViewById(R.id.cbMic);
        cbInt = findViewById(R.id.cbInt);
        spRes = findViewById(R.id.spRes);
        list = findViewById(R.id.list);

        cbMic.setChecked(cfg.mic);
        cbInt.setChecked(cfg.internal);

        ArrayAdapter<String> resAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
                new String[]{"720p", "1080p", "1440p (2K)", "2160p (4K)"});
        resAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spRes.setAdapter(resAdapter);
        spRes.setSelection(cfg.res);

        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, recNames);
        list.setAdapter(adapter);

        recBtn.setOnClickListener(v -> onRecClick());
        findViewById(R.id.btnA11y).setOnClickListener(v -> {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            Toast.makeText(this, "Enable 'Robin Rec' in Accessibility", Toast.LENGTH_LONG).show();
        });
        list.setOnItemClickListener((parent, view, pos, id) -> {
            if (pos < recUris.size()) {
                Intent v = new Intent(Intent.ACTION_VIEW).setDataAndType(recUris.get(pos), "video/mp4")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(v);
            }
        });

        if (Build.VERSION.SDK_INT >= 26) {
            registerReceiver(stateReceiver, new IntentFilter(RecService.A_STATE), Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stateReceiver, new IntentFilter(RecService.A_STATE));
        }
        refreshState();
        loadRecordings();
    }

    private void onRecClick() {
        if (RecService.state == RecService.REC) {
            startService(new Intent(this, RecService.class).setAction(RecService.A_STOP));
            return;
        }
        cfg.mic = cbMic.isChecked();
        cfg.internal = cbInt.isChecked();
        cfg.res = spRes.getSelectedItemPosition();
        Cfg.save(this, cfg);

        Intent capture = mpm.createScreenCaptureIntent();
        startActivityForResult(capture, REQ_CAPTURE);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_CAPTURE && res == RESULT_OK && data != null) {
            Intent svc = new Intent(this, RecService.class).setAction(RecService.A_START);
            svc.putExtra("code", res);
            svc.putExtra("data", data);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc); else startService(svc);
        }
    }

    private void refreshState() {
        if (RecService.state == RecService.REC) {
            recBtn.setText("STOP RECORDING");
            status.setText("Recording...");
        } else {
            recBtn.setText("START RECORDING");
            status.setText("Idle");
        }
    }

    private void loadRecordings() {
        recNames.clear();
        recUris.clear();
        String[] proj = {MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME};
        String sel = null;
        String[] args = null;
        if (Build.VERSION.SDK_INT >= 29) {
            sel = MediaStore.Video.Media.RELATIVE_PATH + " LIKE ?";
            args = new String[]{"%RobinRec%"};
        }
        try (Cursor c = getContentResolver().query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, proj, sel, args,
                MediaStore.Video.Media.DATE_ADDED + " DESC")) {
            if (c != null) {
                int idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID);
                int nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME);
                while (c.moveToNext()) {
                    long id = c.getLong(idCol);
                    String name = c.getString(nameCol);
                    Uri u = Uri.withAppendedPath(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, String.valueOf(id));
                    recNames.add(name);
                    recUris.add(u);
                }
            }
        } catch (Throwable t) { }
        adapter.notifyDataSetChanged();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshState();
        loadRecordings();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { unregisterReceiver(stateReceiver); } catch (Throwable ignore) { }
    }
}
