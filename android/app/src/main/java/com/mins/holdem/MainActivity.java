package com.mins.holdem;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

public class MainActivity extends Activity {
    private WebView web;
    private int askedOverlay; // 1 플로팅 창 · 2 자동 인식

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF0C1A17);
        getWindow().setNavigationBarColor(0xFF0C1A17);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0C1A17);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(8), dp(12), dp(4));
        Button auto = pill("자동 인식", 0xFFE9C46A, 0xFF1B1608);
        auto.setOnClickListener(v -> startAuto());
        Button on = pill("플로팅 창", 0xFF1D302A, 0xFFEEF4F1);
        on.setOnClickListener(v -> startFloat());
        Button off = pill("끄기", 0xFF1D302A, 0xFFEEF4F1);
        off.setOnClickListener(v -> {
            stopService(new Intent(this, FloatService.class));
            stopService(new Intent(this, AutoService.class));
        });
        bar.addView(auto, new LinearLayout.LayoutParams(0, dp(44), 1.2f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        lp.leftMargin = dp(8);
        bar.addView(on, lp);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(dp(70), dp(44));
        lp2.leftMargin = dp(8);
        bar.addView(off, lp2);
        root.addView(bar);

        web = Web.make(this, false);
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.reload();
        if (askedOverlay != 0 && Settings.canDrawOverlays(this)) {
            int a = askedOverlay;
            askedOverlay = 0;
            if (a == 1) startFloat(); else startAuto();
        }
    }

    private boolean needOverlay(int which) {
        if (Settings.canDrawOverlays(this)) return false;
        askedOverlay = which;
        Toast.makeText(this, "「다른 앱 위에 표시」를 허용해 주세요", Toast.LENGTH_LONG).show();
        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        return true;
    }

    /** 자동 인식: 화면 녹화 허락을 받고 포커 앱 화면을 읽어요 */
    private void startAuto() {
        if (needOverlay(2)) return;
        Toast.makeText(this, "다음 창에서 「전체 화면」 또는 포커 앱을 골라 시작해 주세요", Toast.LENGTH_LONG).show();
        startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(), 7);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 7) return;
        if (res != RESULT_OK || data == null) { Toast.makeText(this, "화면 읽기를 허락해야 자동 인식이 돼요", Toast.LENGTH_LONG).show(); return; }
        stopService(new Intent(this, FloatService.class));
        startForegroundService(new Intent(this, AutoService.class).putExtra("code", res).putExtra("data", data));
        Toast.makeText(this, "포커 앱을 켜면 테이블 위에 승률이 떠요", Toast.LENGTH_LONG).show();
        moveTaskToBack(true);
    }

    private void startFloat() {
        if (needOverlay(1)) return;
        Intent i = new Intent(this, FloatService.class);
        startForegroundService(i);
        moveTaskToBack(true);
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    private Button pill(String t, int bg, int fg) {
        Button b = new Button(this);
        b.setText(t);
        b.setTextColor(fg);
        b.setAllCaps(false);
        b.setTextSize(15);
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(dp(12));
        b.setBackground(d);
        b.setStateListAnimator(null);
        return b;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
