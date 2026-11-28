package com.mins.holdem;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** 자동 인식: 화면을 0.7초마다 읽어 내 카드·공개 카드·상대 인원을 알아내고, 테이블 빈 곳에 승률을 띄워요. */
public class AutoService extends Service {
    private static final int TICK_MS = 700, LEARN_HITS = 2, MAX_LEARNED = 300;
    private static final float[] ALPHAS = {1f, 0.7f, 0.4f};

    private MediaProjection mp;
    private VirtualDisplay vd;
    private ImageReader ir;
    private HandlerThread th;
    private Handler bg;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private LinearLayout pill;
    private TextView big, small, cards;
    private SharedPreferences sp;
    private Reader reader;
    private TextRecognizer ocr;
    private volatile boolean ocrBusy;
    private String lastKey = "", shownKey = "";
    private int lastOpp = 1, H;
    private final Random rnd = new Random();
    private final List<Reader.Tpl> pending = new ArrayList<>();
    private final List<Integer> pendingHits = new ArrayList<>();

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i == null || "STOP".equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (mp != null) return START_NOT_STICKY;
        startFg();
        MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
        Intent data = i.getParcelableExtra("data");
        try { mp = data == null ? null : mpm.getMediaProjection(i.getIntExtra("code", 0), data); } catch (Exception e) { mp = null; }
        if (mp == null) { stopSelf(); return START_NOT_STICKY; }
        mp.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() { ui.post(AutoService.this::stopSelf); }
        }, ui);

        sp = getSharedPreferences("auto", MODE_PRIVATE);
        reader = new Reader();
        for (String s : sp.getString("tpl", "").split("\n")) if (s.length() > 4) try { reader.ranks.add(Reader.decode(s)); } catch (Exception ignored) {}
        ocr = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);

        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        int w = dm.widthPixels;
        H = dm.heightPixels;
        buildPill();

        th = new HandlerThread("holdem-auto");
        th.start();
        bg = new Handler(th.getLooper());
        ir = ImageReader.newInstance(w, H, PixelFormat.RGBA_8888, 2);
        vd = mp.createVirtualDisplay("holdem", w, H, dm.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, ir.getSurface(), null, bg);
        bg.postDelayed(tick, TICK_MS);
        return START_NOT_STICKY;
    }

    private void startFg() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("auto", "자동 인식", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 2, new Intent(this, AutoService.class).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "auto").setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("홀덤 자동 인식이 켜져 있어요").setContentText("눌러서 끄기")
                .setContentIntent(stop).setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(2, n);
    }

    // ---------- 화면 읽기 (백그라운드 스레드) ----------
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            Image img = null;
            try {
                img = ir.acquireLatestImage();
                if (img != null) process(img);
            } catch (Exception ignored) {
            } finally {
                if (img != null) img.close();
            }
            bg.postDelayed(this, TICK_MS);
        }
    };

    private void process(Image img) {
        Image.Plane pl = img.getPlanes()[0];
        final ByteBuffer buf = pl.getBuffer();
        final int rs = pl.getRowStride(), ps = pl.getPixelStride(), w = img.getWidth(), h = img.getHeight();
        if (w > h) { shownKey = ""; show(null, null, null, 0); return; } // 가로 화면은 건너뜀
        Reader.Pix p = new Reader.Pix() {
            public int w() { return w; }
            public int h() { return h; }
            public int rgb(int x, int y) {
                int i = y * rs + x * ps;
                return (buf.get(i) & 255) << 16 | (buf.get(i + 1) & 255) << 8 | (buf.get(i + 2) & 255);
            }
        };
        Reader.Result r = reader.read(p);

        List<Reader.Slot> unknown = new ArrayList<>();
        for (Reader.Slot s : r.hand) if (s.present && s.rank == 0) unknown.add(s);
        for (Reader.Slot s : r.board) if (s.present && s.rank == 0) unknown.add(s);
        if (!unknown.isEmpty() && !ocrBusy) runOcr(p, unknown);

        if (!r.hand[0].present || !r.hand[1].present) { lastKey = ""; shownKey = ""; show(null, null, null, 0); return; }
        int nb = 0;
        for (Reader.Slot s : r.board) if (s.present) nb++;
        for (int k = 0; k < nb; k++) if (!r.board[k].present) return; // 카드가 깔리는 중
        if (nb == 1 || nb == 2) return;

        int[] hole = {r.hand[0].card(), r.hand[1].card()};
        int[] board = new int[nb];
        StringBuilder key = new StringBuilder(), label = new StringBuilder();
        label.append(r.hand[0].label()).append(' ').append(r.hand[1].label()).append("  |  ");
        boolean ok = hole[0] >= 0 && hole[1] >= 0;
        for (int k = 0; k < nb; k++) { board[k] = r.board[k].card(); ok &= board[k] >= 0; label.append(r.board[k].label()).append(' '); }
        if (!ok) { shownKey = ""; show("…", "카드 읽는 중", label.toString(), 0); return; }
        boolean[] seen = new boolean[52];
        for (int c : hole) { if (seen[c]) return; seen[c] = true; }
        for (int c : board) { if (seen[c]) return; seen[c] = true; }

        int opp = r.opponents > 0 ? r.opponents : lastOpp;
        lastOpp = opp;
        for (int c : hole) key.append(c).append(',');
        for (int c : board) key.append(c).append(',');
        key.append(opp);
        String k = key.toString();
        boolean stable = k.equals(lastKey);
        lastKey = k;
        if (!stable || k.equals(shownKey)) return; // 두 번 연속 같게 읽혀야 계산
        shownKey = k;

        double eq = Eval.equity(hole, board, opp, 30000, rnd);
        String hand;
        if (nb == 0) hand = "프리플랍";
        else {
            int[] all = new int[2 + nb];
            all[0] = hole[0]; all[1] = hole[1];
            System.arraycopy(board, 0, all, 2, nb);
            hand = Eval.NAMES[Eval.category(Eval.score(all, all.length))];
        }
        double base = 1.0 / (opp + 1);
        int color = eq >= base * 1.25 ? 0xFF5BD68A : eq <= base * 0.8 ? 0xFFFF6B6B : 0xFFE9C46A;
        show(String.format("%.1f%%", eq * 100), "상대 " + opp + "명 · " + hand, label.toString().trim(), color);
    }

    // ---------- 처음 보는 숫자는 글자 인식으로 읽고, 두 번 같게 읽히면 모양을 저장 ----------
    private void runOcr(Reader.Pix p, List<Reader.Slot> unk) {
        int gh = 64, gap = 90, pad = 40;
        int[] gw = new int[unk.size()];
        int sw = pad;
        for (int i = 0; i < unk.size(); i++) {
            Reader.Slot s = unk.get(i);
            gw[i] = Math.max(8, (s.gx1 - s.gx0 + 1) * gh / (s.gy1 - s.gy0 + 1));
            sw += gw[i] + gap;
        }
        sw += pad - gap;
        int sh = gh + 2 * pad;
        int[] px = new int[sw * sh];
        java.util.Arrays.fill(px, 0xFFFFFFFF);
        final int[][] range = new int[unk.size()][2];
        final float[][] sigs = new float[unk.size()][];
        int x = pad;
        for (int i = 0; i < unk.size(); i++) {
            Reader.Slot s = unk.get(i);
            int srcW = s.gx1 - s.gx0 + 1, srcH = s.gy1 - s.gy0 + 1;
            for (int ty = 0; ty < gh; ty++) for (int tx = 0; tx < gw[i]; tx++) {
                int c = p.rgb(s.gx0 + tx * srcW / gw[i], s.gy0 + ty * srcH / gh);
                if (Reader.ink(c) != 0) px[(pad + ty) * sw + x + tx] = 0xFF000000;
            }
            range[i][0] = x - gap / 2;
            range[i][1] = x + gw[i] + gap / 2;
            sigs[i] = s.rankSig;
            x += gw[i] + gap;
        }
        Bitmap bm = Bitmap.createBitmap(px, sw, sh, Bitmap.Config.ARGB_8888);
        ocrBusy = true;
        ocr.process(InputImage.fromBitmap(bm, 0))
                .addOnSuccessListener(text -> bg.post(() -> learn(text, range, sigs)))
                .addOnCompleteListener(t -> ocrBusy = false);
    }

    private void learn(Text text, int[][] range, float[][] sigs) {
        StringBuilder[] got = new StringBuilder[range.length];
        for (Text.TextBlock b : text.getTextBlocks()) for (Text.Line l : b.getLines()) for (Text.Element e : l.getElements()) {
            Rect bb = e.getBoundingBox();
            if (bb == null) continue;
            int cx = bb.centerX();
            for (int i = 0; i < range.length; i++) if (cx >= range[i][0] && cx < range[i][1]) {
                if (got[i] == null) got[i] = new StringBuilder();
                got[i].append(e.getText());
            }
        }
        for (int i = 0; i < range.length; i++) {
            if (got[i] == null || sigs[i] == null) continue;
            char rank = parseRank(got[i].toString());
            if (rank == 0) continue;
            int hit = -1;
            for (int j = 0; j < pending.size(); j++) if (Reader.dist(pending.get(j).sig, sigs[i]) < Reader.RANK_TH) { hit = j; break; }
            if (hit < 0) { pending.add(new Reader.Tpl(rank, sigs[i])); pendingHits.add(1); continue; }
            if (pending.get(hit).rank != rank) { pending.set(hit, new Reader.Tpl(rank, sigs[i])); pendingHits.set(hit, 1); continue; }
            int n = pendingHits.get(hit) + 1;
            if (n < LEARN_HITS) { pendingHits.set(hit, n); continue; }
            pending.remove(hit);
            pendingHits.remove(hit);
            reader.ranks.add(new Reader.Tpl(rank, sigs[i]));
            String all = sp.getString("tpl", "");
            String[] lines = all.isEmpty() ? new String[0] : all.split("\n");
            StringBuilder sb = new StringBuilder();
            for (int j = Math.max(0, lines.length - MAX_LEARNED + 1); j < lines.length; j++) sb.append(lines[j]).append('\n');
            sb.append(Reader.encode(rank, sigs[i]));
            sp.edit().putString("tpl", sb.toString()).apply();
        }
    }

    /** 글자 인식 결과 → 랭크 문자(23456789TJQKA), 모르면 0 */
    static char parseRank(String t) {
        t = t.toUpperCase().replaceAll("[^0-9A-Z|]", "");
        if (t.isEmpty()) return 0;
        if (t.length() >= 2) {
            if (t.length() == 2 && "1IL|".indexOf(t.charAt(0)) >= 0 && "0OQD".indexOf(t.charAt(1)) >= 0) return 'T';
            return 0;
        }
        char c = t.charAt(0);
        switch (c) {
            case 'O': case '0': return 'Q';
            case 'B': return '8';
            case 'S': return '5';
            case 'G': return '6';
            case 'Z': return '2';
            case 'T': return '7';
        }
        return "A23456789JQK".indexOf(c) >= 0 ? c : 0;
    }

    // ---------- 테이블 위 승률 표시 ----------
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void buildPill() {
        pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.VERTICAL);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(14), dp(5), dp(14), dp(6));
        GradientDrawable bgd = new GradientDrawable();
        bgd.setColor(0xD90C1A17);
        bgd.setCornerRadius(dp(16));
        bgd.setStroke(dp(1), 0xFFE9C46A);
        pill.setBackground(bgd);
        big = new TextView(this);
        big.setTextSize(24);
        big.setTypeface(Typeface.DEFAULT_BOLD);
        big.setTextColor(0xFFE9C46A);
        big.setGravity(Gravity.CENTER);
        small = new TextView(this);
        small.setTextSize(11);
        small.setTextColor(0xFFCFE0D8);
        small.setGravity(Gravity.CENTER);
        cards = new TextView(this);
        cards.setTextSize(11);
        cards.setTextColor(0xFF93A89F);
        cards.setGravity(Gravity.CENTER);
        cards.setVisibility(sp.getBoolean("detail", false) ? View.VISIBLE : View.GONE);
        pill.addView(big);
        pill.addView(small);
        pill.addView(cards);
        pill.setAlpha(ALPHAS[sp.getInt("alpha", 0) % ALPHAS.length]);
        pill.setOnTouchListener(drag());
        lp = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.x = sp.getInt("ax", 0);
        lp.y = sp.getInt("ay", Math.round(H * 0.47f)); // 공개 카드 아래 · 블라인드 글자 위 빈 곳
        setIdle();
        wm.addView(pill, lp);
    }

    private void setIdle() {
        big.setText("♠");
        big.setTextColor(0xFF93A89F);
        small.setText("다음 핸드 대기");
        cards.setText("");
    }

    private void show(String b, String s, String c, int color) {
        ui.post(() -> {
            if (pill == null) return;
            if (b == null) { setIdle(); return; }
            big.setText(b);
            big.setTextColor(color == 0 ? 0xFF93A89F : color);
            small.setText(s);
            cards.setText(c);
        });
    }

    /** 끌어서 옮기기 · 짧게 누르면 읽은 카드 보기 · 길게 누르면 투명도 100→70→40% */
    private View.OnTouchListener drag() {
        return new View.OnTouchListener() {
            float sx, sy; int ox, oy; boolean moved; long down;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX(); sy = e.getRawY(); ox = lp.x; oy = lp.y; moved = false; down = e.getEventTime();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - sx, dy = e.getRawY() - sy;
                        if (Math.abs(dx) + Math.abs(dy) > dp(6)) moved = true;
                        if (moved) { lp.x = ox + (int) dx; lp.y = oy + (int) dy; wm.updateViewLayout(pill, lp); }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) sp.edit().putInt("ax", lp.x).putInt("ay", lp.y).apply();
                        else if (e.getEventTime() - down > 500) {
                            int a = (sp.getInt("alpha", 0) + 1) % ALPHAS.length;
                            sp.edit().putInt("alpha", a).apply();
                            pill.setAlpha(ALPHAS[a]);
                        } else {
                            boolean d = !sp.getBoolean("detail", false);
                            sp.edit().putBoolean("detail", d).apply();
                            cards.setVisibility(d ? View.VISIBLE : View.GONE);
                        }
                        return true;
                }
                return false;
            }
        };
    }

    @Override
    public void onDestroy() {
        if (bg != null) {
            bg.removeCallbacksAndMessages(null);
            final VirtualDisplay v = vd;
            final ImageReader r = ir;
            bg.post(() -> { if (v != null) v.release(); if (r != null) r.close(); });
            th.quitSafely();
        }
        if (mp != null) try { mp.stop(); } catch (Exception ignored) {}
        if (pill != null) try { wm.removeView(pill); } catch (Exception ignored) {}
        pill = null;
        if (ocr != null) ocr.close();
        super.onDestroy();
    }
}
