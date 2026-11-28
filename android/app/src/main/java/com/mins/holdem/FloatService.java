package com.mins.holdem;

import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.content.res.ColorStateList;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** 다른 앱 위에 떠 있는 계산기 창: 끌어서 옮기기 · 투명도(20~100%) · 크기 3단계 · 접으면 승률 고리 동그라미(가장자리에 붙음) */
public class FloatService extends Service {
    private static final int[][] SIZES = {{300, 430}, {340, 540}, {390, 660}};
    private static final int BUBBLE = 64;
    /** 앱 화면이 「켜짐」 표시에 써요 */
    static volatile boolean running;

    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private SharedPreferences sp;
    private FrameLayout root;
    private LinearLayout panel, alphaRow;
    private WebView web;
    private Ui.Ring bubble;
    private boolean mini;
    private ValueAnimator sizeAnim;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (!mini || web == null) return;
            web.evaluateJavascript("(function(){var e=document.getElementById('equity'),b=document.getElementById('badge');"
                    + "return e?(e.dataset.v||e.textContent)+'|'+(b?b.className:''):''})()", v -> {
                String s = v == null ? "" : v.replace("\"", "").trim();
                String[] parts = s.split("\\|");
                float eq = -1;
                try { eq = Float.parseFloat(parts[0].replace("%", "").trim()); } catch (Exception ignored) {}
                String cls = parts.length > 1 ? parts[1] : "";
                int col = cls.contains("good") ? Ui.MINT : cls.contains("bad") ? Ui.BAD : cls.contains("mid") ? 0xFFF2B457 : Ui.GOLD;
                bubble.set(eq, col);
            });
            h.postDelayed(this, 1000);
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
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

    private TextView icon(int type, View.OnClickListener l) {
        TextView b = Ui.btn(this, "", type, Ui.Style.ICON);
        b.setOnClickListener(l);
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(38), dp(38)));
        return b;
    }

    private void build() {
        root = new FrameLayout(this);

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Ui.BG);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), 0x33FFFFFF);
        panel.setBackground(bg);
        panel.setClipToOutline(true);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), 0, dp(4), 0);
        bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF182B26, 0xFF111F1B}));
        TextView title = new TextView(this);
        title.setText("홀덤");
        title.setTextColor(Ui.GOLD);
        title.setTextSize(13);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        Ui.Icon grip = new Ui.Icon(this, Ui.GRIP, 0xFF6F877E);
        grip.setBounds(0, 0, dp(16), dp(16));
        title.setCompoundDrawables(grip, null, null, null);
        title.setCompoundDrawablePadding(dp(4));
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setOnTouchListener(drag(null));
        bar.addView(title, new LinearLayout.LayoutParams(0, dp(40), 1f));
        bar.addView(icon(Ui.OPACITY, v -> toggleAlphaRow()));
        bar.addView(icon(Ui.RESIZE, v -> cycleSize()));
        bar.addView(icon(Ui.COLLAPSE, v -> setMini(true)));
        bar.addView(icon(Ui.CLOSE, v -> close()));
        panel.addView(bar);

        alphaRow = new LinearLayout(this);
        alphaRow.setGravity(Gravity.CENTER_VERTICAL);
        alphaRow.setPadding(dp(12), 0, dp(8), 0);
        alphaRow.setBackgroundColor(0xFF111F1B);
        TextView al = new TextView(this);
        al.setTextColor(Ui.MUTED);
        al.setTextSize(12);
        float a = sp.getFloat("alpha", 0.92f);
        al.setText("투명도 " + Math.round(a * 100) + "%");
        alphaRow.addView(al, new LinearLayout.LayoutParams(dp(80), ViewGroup.LayoutParams.WRAP_CONTENT));
        SeekBar sb = new SeekBar(this);
        sb.setMax(80);
        sb.setProgress(Math.round(a * 100) - 20);
        sb.setProgressTintList(ColorStateList.valueOf(Ui.GOLD));
        sb.setThumbTintList(ColorStateList.valueOf(Ui.GOLD_HI));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(0x40FFFFFF));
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
        alphaRow.addView(sb, new LinearLayout.LayoutParams(0, dp(38), 1f));
        alphaRow.setVisibility(View.GONE);
        panel.addView(alphaRow);

        web = Web.make(this, true);
        panel.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(panel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        bubble = new Ui.Ring(this);
        bubble.setElevation(dp(6));
        bubble.setVisibility(View.GONE);
        bubble.setOnTouchListener(drag(() -> setMini(false)));
        root.addView(bubble, new FrameLayout.LayoutParams(dp(BUBBLE), dp(BUBBLE)));

        int[] s = SIZES[Math.max(0, Math.min(2, sp.getInt("size", 1)))];
        lp = new WindowManager.LayoutParams(dp(s[0]), dp(s[1]), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = sp.getInt("x", dp(16));
        lp.y = sp.getInt("y", dp(100));
        root.setAlpha(a);
        wm.addView(root, lp);
        popIn(panel);
    }

    /** 튕기듯 나타나기 */
    private void popIn(View v) {
        v.setPivotX(0);
        v.setPivotY(0);
        v.setScaleX(0.88f);
        v.setScaleY(0.88f);
        v.setAlpha(0f);
        v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(380).setInterpolator(new OvershootInterpolator(1.6f)).start();
    }

    private void toggleAlphaRow() {
        boolean show = alphaRow.getVisibility() != View.VISIBLE;
        if (show) {
            alphaRow.setVisibility(View.VISIBLE);
            alphaRow.setAlpha(0f);
            alphaRow.setTranslationY(-dp(8));
            alphaRow.animate().alpha(1f).translationY(0).setDuration(220).setInterpolator(new DecelerateInterpolator()).start();
        } else {
            alphaRow.animate().alpha(0f).translationY(-dp(8)).setDuration(160).withEndAction(() -> alphaRow.setVisibility(View.GONE)).start();
        }
    }

    /** 창 크기를 부드럽게 바꿔요 */
    private void animateSize(int w, int hgt, Runnable end) {
        if (sizeAnim != null) sizeAnim.cancel();
        final int w0 = lp.width, h0 = lp.height;
        sizeAnim = ValueAnimator.ofFloat(0, 1);
        sizeAnim.setDuration(260);
        sizeAnim.setInterpolator(new DecelerateInterpolator(2f));
        sizeAnim.addUpdateListener(an -> {
            float k = (float) an.getAnimatedValue();
            lp.width = Math.round(w0 + (w - w0) * k);
            lp.height = Math.round(h0 + (hgt - h0) * k);
            try { wm.updateViewLayout(root, lp); } catch (Exception ignored) {}
        });
        if (end != null) sizeAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator x) { end.run(); }
        });
        sizeAnim.start();
    }

    private void cycleSize() {
        int i = (sp.getInt("size", 1) + 1) % SIZES.length;
        sp.edit().putInt("size", i).apply();
        animateSize(dp(SIZES[i][0]), dp(SIZES[i][1]), null);
    }

    private void setMini(boolean m) {
        if (m == mini) return;
        mini = m;
        h.removeCallbacks(poll);
        if (m) {
            // 창이 동그라미 쪽으로 줄어들며 사라진 뒤, 승률 고리가 튕겨 나와요
            panel.setPivotX(0);
            panel.setPivotY(0);
            panel.animate().scaleX(0.6f).scaleY(0.6f).alpha(0f).setDuration(170).withEndAction(() -> {
                if (!mini) return;
                panel.setVisibility(View.GONE);
                alphaRow.setVisibility(View.GONE);
                lp.width = dp(BUBBLE);
                lp.height = dp(BUBBLE);
                try { wm.updateViewLayout(root, lp); } catch (Exception ignored) {}
                bubble.setVisibility(View.VISIBLE);
                bubble.setScaleX(0.4f);
                bubble.setScaleY(0.4f);
                bubble.setAlpha(0f);
                bubble.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(360).setInterpolator(new OvershootInterpolator(2.2f)).start();
                snapToEdge();
                h.post(poll);
            }).start();
        } else {
            bubble.animate().scaleX(0.4f).scaleY(0.4f).alpha(0f).setDuration(140).withEndAction(() -> {
                if (mini) return;
                bubble.setVisibility(View.GONE);
                int[] s = SIZES[sp.getInt("size", 1)];
                DisplayMetrics dm = getResources().getDisplayMetrics();
                lp.width = dp(s[0]);
                lp.height = dp(s[1]);
                lp.x = Math.max(0, Math.min(dm.widthPixels - lp.width, lp.x));
                try { wm.updateViewLayout(root, lp); } catch (Exception ignored) {}
                panel.setVisibility(View.VISIBLE);
                popIn(panel);
            }).start();
        }
    }

    /** 동그라미를 놓으면 가까운 화면 가장자리로 미끄러져 붙어요 */
    private void snapToEdge() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int w = dp(BUBBLE), from = lp.x;
        int to = from + w / 2 < dm.widthPixels / 2 ? dp(6) : dm.widthPixels - w - dp(6);
        if (from == to) return;
        ValueAnimator va = ValueAnimator.ofInt(from, to);
        va.setDuration(320);
        va.setInterpolator(new OvershootInterpolator(1.2f));
        va.addUpdateListener(an -> {
            lp.x = (int) an.getAnimatedValue();
            try { wm.updateViewLayout(root, lp); } catch (Exception ignored) {}
        });
        va.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator x) { sp.edit().putInt("x", lp.x).putInt("y", lp.y).apply(); }
        });
        va.start();
    }

    private void close() {
        root.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).setDuration(160).withEndAction(this::stopSelf).start();
    }

    private View.OnTouchListener drag(Runnable tap) {
        return new View.OnTouchListener() {
            float sx, sy; int ox, oy; boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX(); sy = e.getRawY(); ox = lp.x; oy = lp.y; moved = false;
                        if (tap != null) v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - sx, dy = e.getRawY() - sy;
                        if (Math.abs(dx) + Math.abs(dy) > dp(6)) moved = true;
                        if (moved) { lp.x = ox + (int) dx; lp.y = oy + (int) dy; wm.updateViewLayout(root, lp); }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (tap != null) v.animate().scaleX(1f).scaleY(1f).setDuration(300).setInterpolator(new OvershootInterpolator(3f)).start();
                        if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) return true;
                        if (!moved) { if (tap != null) tap.run(); }
                        else if (mini) snapToEdge();
                        else sp.edit().putInt("x", lp.x).putInt("y", lp.y).apply();
                        return true;
                }
                return false;
            }
        };
    }

    @Override
    public void onDestroy() {
        running = false;
        h.removeCallbacks(poll);
        if (sizeAnim != null) sizeAnim.cancel();
        try { wm.removeView(root); } catch (Exception ignored) {}
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
