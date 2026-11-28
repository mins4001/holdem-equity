package com.mins.holdem;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.animation.ValueAnimator;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.widget.Toast;

public class MainActivity extends Activity {
    private WebView web;
    private int askedOverlay; // 1 플로팅 창 · 2 자동 인식
    private TextView state, autoBtn, floatBtn, offBtn;
    private View dot;
    private ValueAnimator pulse;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        // 머리: 로고 · 이름 · 지금 켜진 기능
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(16), dp(14), dp(16), dp(6));
        TextView logo = new TextView(this);
        GradientDrawable lg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFFF6D27C, 0xFFC98F30});
        lg.setCornerRadius(dp(11));
        logo.setBackground(lg);
        logo.setElevation(dp(4));
        Ui.Icon spade = new Ui.Icon(this, Ui.SPADE, 0xFF2A1E05);
        spade.setBounds(0, 0, dp(18), dp(18));
        logo.setCompoundDrawables(spade, null, null, null);
        logo.setPadding(dp(8), 0, 0, 0);
        logo.setGravity(Gravity.CENTER);
        head.addView(logo, new LinearLayout.LayoutParams(dp(34), dp(34)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(11), 0, 0, 0);
        TextView title = new TextView(this);
        title.setText("홀덤 에퀴티");
        title.setTextColor(Ui.INK);
        title.setTextSize(18);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(-0.02f);
        names.addView(title);
        LinearLayout stateRow = new LinearLayout(this);
        stateRow.setGravity(Gravity.CENTER_VERTICAL);
        dot = new View(this);
        stateRow.addView(dot, new LinearLayout.LayoutParams(dp(7), dp(7)));
        state = new TextView(this);
        state.setTextSize(12);
        state.setPadding(dp(6), 0, 0, 0);
        stateRow.addView(state);
        names.addView(stateRow);
        head.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(head);

        // 버튼: 자동 인식 · 플로팅 창 · 끄기
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(6), dp(12), dp(8));
        autoBtn = Ui.btn(this, "자동 인식", Ui.SCAN, Ui.Style.PRIMARY);
        autoBtn.setOnClickListener(v -> startAuto());
        floatBtn = Ui.btn(this, "플로팅 창", Ui.LAYERS, Ui.Style.SECONDARY);
        floatBtn.setOnClickListener(v -> startFloat());
        offBtn = Ui.btn(this, "끄기", Ui.POWER, Ui.Style.DANGER);
        offBtn.setOnClickListener(v -> {
            stopService(new Intent(this, FloatService.class));
            stopService(new Intent(this, AutoService.class));
            Toast.makeText(this, "모두 껐어요", Toast.LENGTH_SHORT).show();
            ui.postDelayed(this::refresh, 250);
        });
        bar.addView(autoBtn, new LinearLayout.LayoutParams(0, dp(48), 1.25f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        lp.leftMargin = dp(8);
        bar.addView(floatBtn, lp);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
        lp2.leftMargin = dp(8);
        bar.addView(offBtn, lp2);
        root.addView(bar);

        web = Web.make(this, false);
        web.setAlpha(0f);
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        // 처음 열 때: 위에서부터 차례로 떠오르기
        View[] in = {head, autoBtn, floatBtn, offBtn};
        for (int i = 0; i < in.length; i++) {
            in[i].setAlpha(0f);
            in[i].setTranslationY(dp(10));
            in[i].animate().alpha(1f).translationY(0).setStartDelay(60L * i).setDuration(450).setInterpolator(new DecelerateInterpolator(2f)).start();
        }
        web.animate().alpha(1f).setStartDelay(200).setDuration(500).start();
        refresh();

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    /** 지금 켜진 기능을 머리 줄에 보여 주고, 켜져 있으면 점이 천천히 깜빡여요 */
    private void refresh() {
        boolean a = AutoService.running, f = FloatService.running;
        state.setText(a ? "자동 인식 켜짐 · 포커 앱 위에 승률 표시 중" : f ? "플로팅 창 켜짐" : "꺼져 있음 · 아래에서 바로 계산할 수 있어요");
        state.setTextColor(a || f ? 0xFFA9EFCF : Ui.MUTED);
        dot.setBackground(Ui.round(a || f ? Ui.MINT : 0xFF4A5E57, dp(4)));
        dot.animate().cancel();
        if (pulse != null) pulse.cancel();
        if (a || f) {
            pulse = ValueAnimator.ofFloat(1f, 0.25f);
            pulse.setDuration(900);
            pulse.setRepeatMode(ValueAnimator.REVERSE);
            pulse.setRepeatCount(ValueAnimator.INFINITE);
            pulse.addUpdateListener(v -> dot.setAlpha((float) v.getAnimatedValue()));
            pulse.start();
        } else dot.setAlpha(1f);
        autoBtn.setText(a ? "인식 중" : "자동 인식");
        floatBtn.setText(f ? "창 다시 보기" : "플로팅 창");
        offBtn.setEnabled(a || f);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.reload();
        if (state != null) refresh();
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
    protected void onDestroy() {
        if (pulse != null) pulse.cancel();
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
