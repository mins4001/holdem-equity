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
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * 자동 인식: 화면을 0.7초마다 읽어 내 카드·공개 카드·상대 인원을 알아내고, 테이블 빈 곳에 승률과 베팅 추천을 띄워요.
 * 처음 보는 숫자는 글자 인식(같은 숫자를 세 번 붙여 읽음)으로 배우고, 그래도 못 읽으면 「숫자 알려주기」로 직접 알려 줄 수 있어요.
 */
public class AutoService extends Service {
    // 배운 숫자 저장 이름 tpl2: 빌드 4에서 비교 방식이 바뀌어 예전(tpl)에 배운 것은 버림
    private static final int TICK_MS = 700, LEARN_HITS = 2, MAX_LEARNED = 300, TEACH_AFTER = 4;
    private static final float[] ALPHAS = {1f, 0.7f, 0.4f};
    // 금액 읽는 자리(1080×2340 기준): 팟 · 아래 버튼(체크/콜/벳) · 내 칩
    private static final int[] POT = {300, 615, 780, 740}, BTN = {0, 2115, 1080, 2285}, STACK = {300, 1880, 500, 1945};

    private MediaProjection mp;
    private VirtualDisplay vd;
    private ImageReader ir;
    private HandlerThread th;
    private Handler bg;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private LinearLayout pill, grid;
    private TextView big, small, advice, cards, teachBtn;
    private SharedPreferences sp;
    private Reader reader;
    private TextRecognizer ocr, kor;
    private volatile boolean ocrBusy, korBusy;
    private String lastKey = "", shownKey = "";
    private int lastOpp = 1, H, ticks, unknownTicks;
    private final Random rnd = new Random();
    private final List<Reader.Tpl> pending = new ArrayList<>();
    private final List<Integer> pendingHits = new ArrayList<>();

    // 마지막 계산 결과(백그라운드 스레드에서만 씀)
    private double eq = -1;
    private int opp = 1;
    private String handName = "", cardLabel = "";
    private volatile long pot = -1, call = -1, stack = -1;
    // 직접 알려 줄 숫자
    private volatile float[] teachSig;
    private volatile String teachWhere = "";
    // 진단: 마지막 글자 인식 결과 (짧게 누르면 카드 줄 아래에 보임)
    private volatile String ocrNote = "";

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
        loadLearned();
        ocr = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        kor = TextRecognition.getClient(new KoreanTextRecognizerOptions.Builder().build());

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

    private void loadLearned() {
        reader.ranks.clear();
        reader.ranks.addAll(new Reader().ranks);
        for (String s : sp.getString("tpl2", "").split("\n")) if (s.length() > 4) try { reader.ranks.add(Reader.decode(s)); } catch (Exception ignored) {}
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
        if (w > h) { idle(); return; } // 가로 화면은 건너뜀
        Reader.Pix p = new Reader.Pix() {
            public int w() { return w; }
            public int h() { return h; }
            public int rgb(int x, int y) {
                int i = y * rs + x * ps;
                return (buf.get(i) & 255) << 16 | (buf.get(i + 1) & 255) << 8 | (buf.get(i + 2) & 255);
            }
        };
        Reader.Result r = reader.read(p);
        ticks++;

        // 처음 보는 숫자: 글자 인식으로 배우고, 오래 못 읽으면 직접 알려 주기 버튼
        List<Reader.Slot> unknown = new ArrayList<>();
        List<String> where = new ArrayList<>();
        for (int k = 0; k < 2; k++) if (r.hand[k].present && r.hand[k].rank == 0) { unknown.add(r.hand[k]); where.add("내 카드 " + (k + 1) + "번째"); }
        for (int k = 0; k < 5; k++) if (r.board[k].present && r.board[k].rank == 0) { unknown.add(r.board[k]); where.add("공개 카드 " + (k + 1) + "번째"); }
        if (unknown.isEmpty()) { unknownTicks = 0; setTeach(null, ""); }
        else {
            if (!ocrBusy) runOcr(p, unknown);
            if (++unknownTicks >= TEACH_AFTER) setTeach(unknown.get(0).rankSig, where.get(0));
        }

        if (!r.hand[0].present || !r.hand[1].present) { idle(); return; }
        if (!korBusy && ticks % 2 == 0) readMoney(p);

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
        if (!ok) { shownKey = ""; eq = -1; show("…", "카드 읽는 중", null, 0, withNote(label.toString())); return; }
        boolean[] seen = new boolean[52];
        for (int c : hole) { if (seen[c]) return; seen[c] = true; }
        for (int c : board) { if (seen[c]) return; seen[c] = true; }

        int o = r.opponents > 0 ? r.opponents : lastOpp;
        lastOpp = o;
        for (int c : hole) key.append(c).append(',');
        for (int c : board) key.append(c).append(',');
        key.append(o);
        String k = key.toString();
        boolean stable = k.equals(lastKey);
        lastKey = k;
        if (!stable || k.equals(shownKey)) return; // 두 번 연속 같게 읽혀야 계산
        shownKey = k;

        opp = o;
        eq = Eval.equity(hole, board, o, 30000, rnd);
        if (nb == 0) handName = "프리플랍";
        else {
            int[] all = new int[2 + nb];
            all[0] = hole[0]; all[1] = hole[1];
            System.arraycopy(board, 0, all, 2, nb);
            handName = Eval.NAMES[Eval.category(Eval.score(all, all.length))];
        }
        cardLabel = label.toString().trim();
        render();
    }

    private void idle() {
        lastKey = ""; shownKey = ""; eq = -1;
        pot = call = stack = -1;
        show(null, null, null, 0, null);
    }

    private String withNote(String c) { return ocrNote.isEmpty() ? c : c + "\n" + ocrNote; }

    /** 승률 + 베팅 추천 표시 (백그라운드 스레드) */
    private void render() {
        if (eq < 0) return;
        double base = 1.0 / (opp + 1);
        int color = eq >= base * 1.25 ? Advice.GREEN : eq <= base * 0.8 ? Advice.RED : Advice.YELLOW;
        Advice a = Advice.of(eq, opp, pot, call, stack);
        String adv = a == null ? null : "▶ " + a.text;
        String sub = "상대 " + opp + "명 · " + handName + (pot > 0 ? " · 팟 " + Parse.won(pot) : "");
        show(String.format("%.1f%%", eq * 100), sub, adv, color, withNote(cardLabel), a == null ? 0 : a.color);
    }

    // ---------- 처음 보는 숫자: 세 번 붙여 쓴 그림을 글자 인식으로 읽고, 두 번 같게 읽히면 저장 ----------
    private void runOcr(Reader.Pix p, List<Reader.Slot> unk) {
        int gh = 64, gap = 110, pad = 40, rep = 3;
        int n = unk.size();
        int[] gw = new int[n], sp1 = new int[n];
        int sw = pad;
        for (int i = 0; i < n; i++) {
            Reader.Slot s = unk.get(i);
            gw[i] = Math.max(8, (s.gx1 - s.gx0 + 1) * gh / (s.gy1 - s.gy0 + 1));
            sp1[i] = Math.max(6, gw[i] / 5);
            sw += rep * gw[i] + (rep - 1) * sp1[i] + gap;
        }
        sw += pad - gap;
        int sh = gh + 2 * pad;
        int[] px = new int[sw * sh];
        Arrays.fill(px, 0xFFFFFFFF);
        final int[][] range = new int[n][2];
        final float[][] sigs = new float[n][];
        int x = pad;
        for (int i = 0; i < n; i++) {
            Reader.Slot s = unk.get(i);
            int srcW = s.glyphW, srcH = s.glyphH;
            range[i][0] = x - gap / 2;
            for (int k = 0; k < rep; k++) {
                for (int ty = 0; ty < gh; ty++) for (int tx = 0; tx < gw[i]; tx++)
                    if (s.glyph[(ty * srcH / gh) * srcW + tx * srcW / gw[i]] != 0) px[(pad + ty) * sw + x + tx] = 0xFF000000;
                x += gw[i] + (k < rep - 1 ? sp1[i] : 0);
            }
            range[i][1] = x + gap / 2;
            sigs[i] = s.rankSig;
            x += gap;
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
        StringBuilder note = new StringBuilder();
        for (int i = 0; i < range.length; i++) {
            char rank = got[i] == null ? 0 : Parse.rank(got[i].toString());
            note.append('\'').append(got[i] == null ? "" : got[i]).append("'→").append(rank == 0 ? "?" : rank == 'T' ? "10" : String.valueOf(rank)).append("  ");
            if (got[i] == null || sigs[i] == null) continue;
            if (rank == 0) continue;
            int hit = -1;
            for (int j = 0; j < pending.size(); j++) if (Reader.dist(pending.get(j).sig, sigs[i]) < Reader.RANK_TH) { hit = j; break; }
            if (hit < 0) { pending.add(new Reader.Tpl(rank, sigs[i])); pendingHits.add(1); continue; }
            if (pending.get(hit).rank != rank) { pending.set(hit, new Reader.Tpl(rank, sigs[i])); pendingHits.set(hit, 1); continue; }
            int c = pendingHits.get(hit) + 1;
            if (c < LEARN_HITS) { pendingHits.set(hit, c); continue; }
            pending.remove(hit);
            pendingHits.remove(hit);
            save(rank, sigs[i]);
        }
        ocrNote = "글자 인식: " + note.toString().trim();
    }

    /** 숫자 모양 저장 (백그라운드 스레드) */
    private void save(char rank, float[] sig) {
        reader.ranks.add(new Reader.Tpl(rank, sig));
        String all = sp.getString("tpl2", "");
        String[] lines = all.isEmpty() ? new String[0] : all.split("\n");
        StringBuilder sb = new StringBuilder();
        for (int j = Math.max(0, lines.length - MAX_LEARNED + 1); j < lines.length; j++) sb.append(lines[j]).append('\n');
        sb.append(Reader.encode(rank, sig));
        sp.edit().putString("tpl2", sb.toString()).apply();
    }

    // ---------- 금액 읽기: 팟 · 콜 금액 · 내 칩 (한국어 글자 인식) ----------
    private void readMoney(Reader.Pix p) {
        float sx = p.w() / (float) Reader.RW, sy = p.h() / (float) Reader.RH;
        int[][] boxes = new int[3][];
        int[][] src = {POT, BTN, STACK};
        int width = 0, height = 0, gap = Math.round(40 * sy);
        for (int i = 0; i < 3; i++) {
            int[] b = {Math.round(src[i][0] * sx), Math.round(src[i][1] * sy), Math.min(p.w(), Math.round(src[i][2] * sx)), Math.min(p.h(), Math.round(src[i][3] * sy))};
            boxes[i] = b;
            width = Math.max(width, b[2] - b[0]);
            height += b[3] - b[1] + gap;
        }
        int[] px = new int[width * height];
        final int[][] band = new int[3][2];
        int y = 0;
        for (int i = 0; i < 3; i++) {
            int[] b = boxes[i];
            band[i][0] = y;
            for (int yy = b[1]; yy < b[3]; yy++, y++) for (int xx = b[0]; xx < b[2]; xx++) px[y * width + (xx - b[0])] = 0xFF000000 | p.rgb(xx, yy);
            band[i][1] = y;
            y += gap;
        }
        Bitmap bm = Bitmap.createBitmap(px, width, height, Bitmap.Config.ARGB_8888);
        korBusy = true;
        kor.process(InputImage.fromBitmap(bm, 0))
                .addOnSuccessListener(text -> bg.post(() -> onMoney(text, band)))
                .addOnCompleteListener(t -> korBusy = false);
    }

    private void onMoney(Text text, int[][] band) {
        StringBuilder[] got = {new StringBuilder(), new StringBuilder(), new StringBuilder()};
        for (Text.TextBlock b : text.getTextBlocks()) for (Text.Line l : b.getLines()) {
            Rect bb = l.getBoundingBox();
            if (bb == null) continue;
            for (int i = 0; i < 3; i++) if (bb.centerY() >= band[i][0] && bb.centerY() < band[i][1]) got[i].append(l.getText()).append('\n');
        }
        long newPot = -1;
        for (String line : got[0].toString().split("\n")) newPot = Math.max(newPot, Parse.money(line));
        long newCall = -1;
        String btn = got[1].toString();
        if (btn.contains("체크")) newCall = 0;
        for (String line : btn.split("\n")) {
            int c = line.indexOf("콜");
            if (c >= 0) { long v = Parse.money(line.substring(c + 1)); if (v > 0) newCall = v; }
            int a = line.indexOf("올인");
            if (a >= 0 && newCall < 0) { long v = Parse.money(line.substring(a + 2)); if (v > 0) newCall = v; }
        }
        long newStack = Parse.money(got[2].toString());
        if (newPot == pot && newCall == call && newStack == stack) return;
        if (newPot > 0) pot = newPot;
        call = newCall;
        if (newStack > 0) stack = newStack;
        render();
    }

    // ---------- 테이블 위 표시 ----------
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView text(float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView chip(String label, int bgc, int fg, View.OnClickListener l) {
        TextView b = text(13, fg, true);
        b.setText(label);
        GradientDrawable d = new GradientDrawable();
        d.setColor(bgc);
        d.setCornerRadius(dp(8));
        b.setBackground(d);
        b.setPadding(dp(8), dp(5), dp(8), dp(5));
        b.setOnClickListener(l);
        return b;
    }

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
        big = text(24, 0xFFE9C46A, true);
        small = text(11, 0xFFCFE0D8, false);
        advice = text(13, Advice.GREY, true);
        advice.setVisibility(View.GONE);
        cards = text(11, 0xFF93A89F, false);
        cards.setVisibility(sp.getBoolean("detail", false) ? View.VISIBLE : View.GONE);
        teachBtn = chip("숫자 알려주기", 0xFFE9C46A, 0xFF1B1608, v -> grid.setVisibility(grid.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        teachBtn.setVisibility(View.GONE);
        pill.addView(big);
        pill.addView(small);
        pill.addView(advice);
        pill.addView(cards);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tl.topMargin = dp(4);
        pill.addView(teachBtn, tl);
        buildGrid();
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

    /** 숫자 고르기 판: A 2 3 4 5 6 7 / 8 9 10 J Q K / 닫기 · 배운 숫자 지우기 */
    private void buildGrid() {
        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setGravity(Gravity.CENTER);
        grid.setVisibility(View.GONE);
        String[][] rows = {{"A", "2", "3", "4", "5", "6", "7"}, {"8", "9", "10", "J", "Q", "K"}};
        for (String[] row : rows) {
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER);
            for (String r : row) {
                final char rank = r.equals("10") ? 'T' : r.charAt(0);
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(36), dp(36));
                l.setMargins(dp(2), dp(3), dp(2), 0);
                line.addView(chip(r, 0xFF1D302A, 0xFFEEF4F1, v -> teach(rank)), l);
            }
            grid.addView(line);
        }
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        l.setMargins(dp(3), dp(5), dp(3), 0);
        line.addView(chip("닫기", 0xFF15241F, 0xFF93A89F, v -> grid.setVisibility(View.GONE)), l);
        line.addView(chip("배운 숫자 지우기", 0xFF3A1E1E, 0xFFFF9B9B, v -> {
            grid.setVisibility(View.GONE);
            bg.post(() -> { sp.edit().remove("tpl2").apply(); pending.clear(); pendingHits.clear(); loadLearned(); shownKey = ""; });
        }), l);
        grid.addView(line);
        pill.addView(grid);
    }

    private void teach(char rank) {
        final float[] sig = teachSig;
        grid.setVisibility(View.GONE);
        teachBtn.setVisibility(View.GONE);
        if (sig == null || bg == null) return;
        bg.post(() -> { save(rank, sig); unknownTicks = 0; teachSig = null; shownKey = ""; });
    }

    /** 오래 못 읽은 숫자가 있으면 「숫자 알려주기」 버튼 (어느 카드인지 표시) */
    private void setTeach(float[] sig, String where) {
        boolean changed = (sig == null) != (teachSig == null) || !where.equals(teachWhere);
        teachSig = sig;
        teachWhere = where;
        if (!changed) return;
        ui.post(() -> {
            if (pill == null) return;
            if (sig == null) { teachBtn.setVisibility(View.GONE); grid.setVisibility(View.GONE); }
            else { teachBtn.setText("숫자 알려주기 · " + where); teachBtn.setVisibility(View.VISIBLE); }
        });
    }

    private void setIdle() {
        big.setText("♠");
        big.setTextColor(0xFF93A89F);
        small.setText("다음 핸드 대기");
        advice.setVisibility(View.GONE);
        cards.setText("");
    }

    private void show(String b, String s, String adv, int color, String c) { show(b, s, adv, color, c, Advice.GREY); }

    private void show(String b, String s, String adv, int color, String c, int advColor) {
        ui.post(() -> {
            if (pill == null) return;
            if (b == null) { setIdle(); return; }
            big.setText(b);
            big.setTextColor(color == 0 ? 0xFF93A89F : color);
            small.setText(s);
            advice.setVisibility(adv == null ? View.GONE : View.VISIBLE);
            if (adv != null) { advice.setText(adv); advice.setTextColor(advColor); }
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
        if (kor != null) kor.close();
        super.onDestroy();
    }
}
