package com.mins.holdem;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** 다른 앱 위에 떠 있는 계산기 창: 끌어서 옮기기 · 투명도(20~100%) · 크기 3단계 · 접으면 승률 동그라미 */
public class FloatService extends Service {
    private static final int[][] SIZES = {{300, 430}, {340, 540}, {390, 660}};
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private SharedPreferences sp;
    private LinearLayout root, bar, alphaRow;
    private WebView web;
    private TextView bubble;
    private boolean mini;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (!mini || web == null) return;
            web.evaluateJavascript("(function(){var e=document.getElementById('equity');return e?e.textContent:''})()", v -> {
                String s = v == null ? "" : v.replace("\"", "").trim();
                bubble.setText(s.isEmpty() || s.equals("—") ? "♠" : "♠\n" + s);
            });
            h.postDelayed(this, 1000);
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        startFg();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        sp = getSharedPreferences("float", MODE_PRIVATE);
        build();
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && "STOP".equals(i.getAction())) stopSelf();
        else if (mini) setMini(false);
        return START_NOT_STICKY;
    }

    private void startFg() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("float", "플로팅 창", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, FloatService.class).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "float").setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("홀덤 플로팅 창이 켜져 있어요").setContentText("눌러서 끄기")
                .setContentIntent(stop).setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView btn(String t, View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(t);
        b.setTextColor(0xFFEEF4F1);
        b.setTextSize(17);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(l);
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(36)));
        return b;
    }

    private void build() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF0C1A17);
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), 0xFF3B5D51);
        root.setBackground(bg);
        root.setClipToOutline(true);

        bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10), 0, dp(2), 0);
        bar.setBackgroundColor(0xFF15241F);
        TextView title = new TextView(this);
        title.setText("⠿  홀덤");
        title.setTextColor(0xFFE9C46A);
        title.setTextSize(13);
        bar.addView(title, new LinearLayout.LayoutParams(0, dp(36), 1f));
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setOnTouchListener(drag(null));
        bar.addView(btn("◐", v -> alphaRow.setVisibility(alphaRow.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE)));
        bar.addView(btn("⤢", v -> cycleSize()));
        bar.addView(btn("—", v -> setMini(true)));
        bar.addView(btn("✕", v -> stopSelf()));
        root.addView(bar);

        alphaRow = new LinearLayout(this);
        alphaRow.setGravity(Gravity.CENTER_VERTICAL);
        alphaRow.setPadding(dp(10), dp(2), dp(10), dp(2));
        alphaRow.setBackgroundColor(0xFF15241F);
        TextView al = new TextView(this);
        al.setTextColor(0xFF93A89F);
        al.setTextSize(12);
        float a = sp.getFloat("alpha", 0.92f);
        al.setText("투명도 " + Math.round(a * 100) + "%");
        alphaRow.addView(al, new LinearLayout.LayoutParams(dp(84), ViewGroup.LayoutParams.WRAP_CONTENT));
        SeekBar sb = new SeekBar(this);
        sb.setMax(80);
        sb.setProgress(Math.round(a * 100) - 20);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) {
                float v = (20 + p) / 100f;
                root.setAlpha(v);
                al.setText("투명도 " + (20 + p) + "%");
                sp.edit().putFloat("alpha", v).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        alphaRow.addView(sb, new LinearLayout.LayoutParams(0, dp(36), 1f));
        alphaRow.setVisibility(View.GONE);
        root.addView(alphaRow);

        web = Web.make(this, true);
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        bubble = new TextView(this);
        bubble.setGravity(Gravity.CENTER);
        bubble.setTextColor(0xFFE9C46A);
        bubble.setTextSize(13);
        bubble.setText("♠");
        bubble.setVisibility(View.GONE);
        bubble.setOnTouchListener(drag(() -> setMini(false)));
        root.addView(bubble, new LinearLayout.LayoutParams(dp(68), dp(68)));

        int[] s = SIZES[Math.max(0, Math.min(2, sp.getInt("size", 1)))];
        lp = new WindowManager.LayoutParams(dp(s[0]), dp(s[1]), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = sp.getInt("x", dp(16));
        lp.y = sp.getInt("y", dp(100));
        root.setAlpha(a);
        wm.addView(root, lp);
    }

    private void cycleSize() {
        int i = (sp.getInt("size", 1) + 1) % SIZES.length;
        sp.edit().putInt("size", i).apply();
        lp.width = dp(SIZES[i][0]);
        lp.height = dp(SIZES[i][1]);
        wm.updateViewLayout(root, lp);
    }

    private void setMini(boolean m) {
        mini = m;
        bar.setVisibility(m ? View.GONE : View.VISIBLE);
        if (m) alphaRow.setVisibility(View.GONE);
        web.setVisibility(m ? View.GONE : View.VISIBLE);
        bubble.setVisibility(m ? View.VISIBLE : View.GONE);
        GradientDrawable bg = (GradientDrawable) root.getBackground();
        bg.setCornerRadius(dp(m ? 34 : 14));
        bg.setStroke(dp(m ? 2 : 1), m ? 0xFFE9C46A : 0xFF3B5D51);
        int[] s = SIZES[sp.getInt("size", 1)];
        lp.width = m ? dp(68) : dp(s[0]);
        lp.height = m ? dp(68) : dp(s[1]);
        wm.updateViewLayout(root, lp);
        h.removeCallbacks(poll);
        if (m) h.post(poll);
    }

    private View.OnTouchListener drag(Runnable tap) {
        return new View.OnTouchListener() {
            float sx, sy; int ox, oy; boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX(); sy = e.getRawY(); ox = lp.x; oy = lp.y; moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - sx, dy = e.getRawY() - sy;
                        if (Math.abs(dx) + Math.abs(dy) > dp(6)) moved = true;
                        if (moved) { lp.x = ox + (int) dx; lp.y = oy + (int) dy; wm.updateViewLayout(root, lp); }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) { if (tap != null) tap.run(); }
                        else sp.edit().putInt("x", lp.x).putInt("y", lp.y).apply();
                        return true;
                }
                return false;
            }
        };
    }

    @Override
    public void onDestroy() {
        h.removeCallbacks(poll);
        try { wm.removeView(root); } catch (Exception ignored) {}
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
