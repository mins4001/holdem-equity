package com.mins.holdem;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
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
    private boolean askedOverlay;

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
        Button on = pill("플로팅 창 켜기", 0xFFE9C46A, 0xFF1B1608);
        on.setOnClickListener(v -> startFloat());
        Button off = pill("끄기", 0xFF1D302A, 0xFFEEF4F1);
        off.setOnClickListener(v -> stopService(new Intent(this, FloatService.class)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        bar.addView(on, lp);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(dp(84), dp(44));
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
        if (askedOverlay && Settings.canDrawOverlays(this)) { askedOverlay = false; startFloat(); }
    }

    private void startFloat() {
        if (!Settings.canDrawOverlays(this)) {
            askedOverlay = true;
            Toast.makeText(this, "「다른 앱 위에 표시」를 허용해 주세요", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            return;
        }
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
