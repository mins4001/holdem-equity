package com.mins.holdem;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.TextView;

import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 직접 그린 버튼·아이콘·승률 고리. 앱 화면 · 플로팅 창 · 자동 인식 표시 창이 같은 모양을 써요. */
final class Ui {
    static final int BG = 0xFF08110F, S1 = 0xFF0F1C19, S2 = 0xFF152622, S3 = 0xFF1C302B, LINE = 0x1AFFFFFF,
            INK = 0xFFF3F6F4, MUTED = 0xFF8EA49B, GOLD = 0xFFF1C76A, GOLD_HI = 0xFFF7D684, GOLD_LO = 0xFFD9A142,
            GOLD_INK = 0xFF241A05, MINT = 0xFF4FDC9F, BAD = 0xFFFF7A7D;

    enum Style { PRIMARY, SECONDARY, DANGER, ICON, CHIP }

    // ---------- 그림 에셋 (assets/img/*.webp, 다은 제작 아이콘 · 카드 무늬) ----------
    private static final Map<String, Bitmap> IMG = new ConcurrentHashMap<>();

    /** 그림 하나: 한 번 읽으면 메모리에 두고 계속 씀. 없으면 null */
    static Bitmap bmp(Context c, String name) {
        Bitmap b = IMG.get(name);
        if (b != null) return b;
        try (InputStream in = c.getAssets().open("img/" + name + ".webp")) {
            b = BitmapFactory.decodeStream(in);
        } catch (Exception e) { return null; }
        if (b != null) IMG.put(name, b);
        return b;
    }

    /** 앱을 열 때 전부 미리 읽어 둠 */
    static void preloadAll(Context c) {
        try {
            String[] files = c.getAssets().list("img");
            if (files != null) for (String f : files) if (f.endsWith(".webp")) bmp(c, f.substring(0, f.length() - 5));
        } catch (Exception ignored) {}
    }

    private static String assetFor(int icon) {
        switch (icon) {
            case SCAN: return "icon-scan";
            case LAYERS: return "icon-float";
            case POWER: return "icon-power";
            case OPACITY: return "icon-opacity";
            case RESIZE: return "icon-resize";
            case COLLAPSE: return "icon-collapse";
            case CLOSE: return "icon-close";
            default: return null;
        }
    }

    /** 아이콘: 그림 에셋이 있으면 그것, 없으면 직접 그린 선 아이콘 */
    static Drawable icon(Context c, int type, int size, Integer tint) {
        String n = assetFor(type);
        Bitmap b = n == null ? null : bmp(c, n);
        Drawable d;
        if (b != null) {
            BitmapDrawable bd = new BitmapDrawable(c.getResources(), b);
            bd.setFilterBitmap(true);
            if (tint != null) bd.setColorFilter(new PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN));
            d = new Sized(bd, size);
        } else {
            Icon ic = new Icon(c, type, tint != null ? tint : GOLD);
            ic.size = size;
            d = ic;
        }
        d.setBounds(0, 0, size, size);
        return d;
    }

    /** 그림을 정해진 크기로 그리는 껍데기 (가운데 정렬용 고유 크기) */
    private static final class Sized extends android.graphics.drawable.LayerDrawable {
        private final int size;
        Sized(Drawable d, int size) { super(new Drawable[]{d}); this.size = size; }
        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
    }

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable round(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    /** 눌리면 살짝 작아졌다가 튕기듯 돌아오는 버튼 */
    static class Btn extends TextView {
        Btn(Context c) { super(c); }

        @Override public void setPressed(boolean p) {
            boolean was = isPressed();
            super.setPressed(p);
            if (was == p || !isEnabled()) return;
            animate().cancel();
            animate().scaleX(p ? 0.93f : 1f).scaleY(p ? 0.93f : 1f).setStartDelay(0)
                    .setDuration(p ? 90 : 420)
                    .setInterpolator(p ? new DecelerateInterpolator() : new OvershootInterpolator(3f)).start();
        }

        @Override public void setEnabled(boolean e) {
            super.setEnabled(e);
            animate().alpha(e ? 1f : 0.32f).setStartDelay(0).setDuration(220).start();
        }
    }

    static Btn btn(Context c, String label, int icon, Style s) {
        Btn b = new Btn(c);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        b.setAllCaps(false);
        b.setClickable(true);
        b.setFocusable(true);
        b.setSingleLine(true);
        b.setIncludeFontPadding(false);
        b.setTypeface(Typeface.create(Typeface.DEFAULT, s == Style.PRIMARY ? Typeface.BOLD : Typeface.NORMAL));
        b.setTextSize(s == Style.CHIP ? 13 : 15);
        int fg, ripple;
        GradientDrawable body;
        float r = s == Style.ICON ? dp(c, 99) : s == Style.CHIP ? dp(c, 10) : dp(c, 14);
        switch (s) {
            case PRIMARY:
                body = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{GOLD_HI, GOLD_LO});
                body.setStroke(dp(c, 1), 0x80F7D684);
                fg = GOLD_INK; ripple = 0x40FFFFFF;
                break;
            case DANGER:
                body = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF3A1F21, 0xFF2C1719});
                body.setStroke(dp(c, 1), 0x33FF7A7D);
                fg = 0xFFFFA3A5; ripple = 0x33FF7A7D;
                break;
            case ICON:
                body = round(0x00000000, r);
                fg = INK; ripple = 0x30FFFFFF;
                break;
            default:
                body = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF1B2E29, 0xFF14241F});
                body.setStroke(dp(c, 1), LINE);
                fg = INK; ripple = 0x26FFFFFF;
        }
        body.setCornerRadius(r);
        b.setTextColor(fg);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), body, round(0xFFFFFFFF, r)));
        if (s == Style.PRIMARY || s == Style.SECONDARY) b.setElevation(dp(c, 3));
        if (icon != 0) {
            int sz = dp(c, s == Style.ICON ? 20 : 20);
            // 금색 버튼 위에선 금색 아이콘이 안 보여 어두운 색으로 칠함
            Drawable ic = icon(c, icon, sz, s == Style.PRIMARY ? Integer.valueOf(GOLD_INK) : s == Style.DANGER ? Integer.valueOf(fg) : null);
            if (label.isEmpty()) {
                // 아이콘만 있는 버튼: 정가운데에 그림
                b.setForeground(ic);
                b.setForegroundGravity(Gravity.CENTER);
            } else {
                b.setCompoundDrawables(ic, null, null, null);
                b.setCompoundDrawablePadding(dp(c, 7));
            }
        }
        int ph = s == Style.ICON ? 0 : s == Style.CHIP ? dp(c, 10) : dp(c, 14);
        b.setPadding(ph, 0, ph, 0);
        return b;
    }

    /** 아이콘 모양 (24칸 기준 좌표로 그림) */
    static final int GRIP = 1, OPACITY = 2, RESIZE = 3, COLLAPSE = 4, CLOSE = 5, SCAN = 6, LAYERS = 7, POWER = 8, SPADE = 9;

    static final class Icon extends Drawable {
        private final int type;
        int size = -1;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Icon(Context c, int type, int color) {
            this.type = type;
            p.setColor(color);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override public void draw(Canvas cv) {
            float s = getBounds().width() / 24f;
            cv.save();
            cv.translate(getBounds().left, getBounds().top);
            cv.scale(s, s);
            p.setStrokeWidth(2f);
            p.setStyle(Paint.Style.STROKE);
            Path a = new Path();
            switch (type) {
                case GRIP:
                    p.setStyle(Paint.Style.FILL);
                    for (int x = 0; x < 2; x++) for (int y = 0; y < 3; y++) cv.drawCircle(9 + x * 6, 6 + y * 6, 1.6f, p);
                    break;
                case OPACITY:
                    cv.drawCircle(12, 12, 8.5f, p);
                    p.setStyle(Paint.Style.FILL);
                    a.arcTo(new RectF(3.5f, 3.5f, 20.5f, 20.5f), 90, 180);
                    a.close();
                    cv.drawPath(a, p);
                    break;
                case RESIZE:
                    a.moveTo(14, 4); a.lineTo(20, 4); a.lineTo(20, 10);
                    a.moveTo(20, 4); a.lineTo(13.5f, 10.5f);
                    a.moveTo(10, 20); a.lineTo(4, 20); a.lineTo(4, 14);
                    a.moveTo(4, 20); a.lineTo(10.5f, 13.5f);
                    cv.drawPath(a, p);
                    break;
                case COLLAPSE:
                    a.moveTo(4, 14); a.lineTo(10, 14); a.lineTo(10, 20);
                    a.moveTo(20, 10); a.lineTo(14, 10); a.lineTo(14, 4);
                    a.moveTo(14, 10); a.lineTo(21, 3);
                    a.moveTo(3, 21); a.lineTo(10, 14);
                    cv.drawPath(a, p);
                    break;
                case CLOSE:
                    a.moveTo(6, 6); a.lineTo(18, 18);
                    a.moveTo(18, 6); a.lineTo(6, 18);
                    cv.drawPath(a, p);
                    break;
                case SCAN:
                    a.moveTo(4, 9); a.lineTo(4, 6); a.quadTo(4, 4, 6, 4); a.lineTo(9, 4);
                    a.moveTo(15, 4); a.lineTo(18, 4); a.quadTo(20, 4, 20, 6); a.lineTo(20, 9);
                    a.moveTo(20, 15); a.lineTo(20, 18); a.quadTo(20, 20, 18, 20); a.lineTo(15, 20);
                    a.moveTo(9, 20); a.lineTo(6, 20); a.quadTo(4, 20, 4, 18); a.lineTo(4, 15);
                    a.moveTo(7.5f, 12); a.lineTo(16.5f, 12);
                    cv.drawPath(a, p);
                    break;
                case LAYERS:
                    cv.drawRoundRect(new RectF(3, 8, 16, 21), 3, 3, p);
                    a.moveTo(8, 8); a.lineTo(8, 6); a.quadTo(8, 3, 11, 3); a.lineTo(18, 3); a.quadTo(21, 3, 21, 6);
                    a.lineTo(21, 13); a.quadTo(21, 16, 18, 16); a.lineTo(16, 16);
                    cv.drawPath(a, p);
                    break;
                case POWER:
                    a.moveTo(12, 3); a.lineTo(12, 11);
                    cv.drawPath(a, p);
                    cv.drawArc(new RectF(4, 5, 20, 21), -55, 290, false, p);
                    break;
                case SPADE:
                    p.setStyle(Paint.Style.FILL);
                    a.moveTo(12, 2);
                    a.cubicTo(9, 6, 4, 8.6f, 4, 13);
                    a.cubicTo(4, 16.5f, 8.5f, 18, 11, 15.6f);
                    a.lineTo(10, 21); a.lineTo(14, 21); a.lineTo(13, 15.6f);
                    a.cubicTo(15.5f, 18, 20, 16.5f, 20, 13);
                    a.cubicTo(20, 8.6f, 15, 6, 12, 2);
                    a.close();
                    cv.drawPath(a, p);
                    break;
            }
            cv.restore();
        }

        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
        @Override public void setAlpha(int a) { p.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** 승률 고리: 바깥 원호가 승률만큼 차고, 값이 바뀌면 부드럽게 따라가요 */
    static final class Ring extends View {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG),
                fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private float value = -1, shown = 0;
        /** false면 가운데 글자 없이 고리만 그려요(자동 인식 표시 창) */
        boolean label = true;
        private int color = MINT;
        private ValueAnimator anim;
        private final Bitmap spade;
        private final Paint img = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF dst = new RectF();

        Ring(Context c) {
            super(c);
            spade = bmp(c, "suit-s");
            img.setColorFilter(new PorterDuffColorFilter(GOLD, PorterDuff.Mode.SRC_IN));
            float w = dp(c, 4);
            track.setStyle(Paint.Style.STROKE); track.setStrokeWidth(w); track.setColor(0x1FFFFFFF);
            arc.setStyle(Paint.Style.STROKE); arc.setStrokeWidth(w); arc.setStrokeCap(Paint.Cap.ROUND); arc.setColor(color);
            fill.setColor(0xF2112420);
            text.setTextAlign(Paint.Align.CENTER);
            text.setColor(INK);
            text.setTypeface(Typeface.DEFAULT_BOLD);
        }

        /** v: 0~100, 모르면 -1 */
        void set(float v, int col) {
            if (v == value && col == color) return;
            float from = shown;
            int fromC = color;
            value = v;
            color = col;
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(0, 1);
            anim.setDuration(650);
            anim.setInterpolator(new DecelerateInterpolator(2f));
            final ArgbEvaluator ev = new ArgbEvaluator();
            final float to = Math.max(0, v);
            anim.addUpdateListener(a -> {
                float k = (float) a.getAnimatedValue();
                shown = from + (to - from) * k;
                arc.setColor((int) ev.evaluate(k, fromC, col));
                invalidate();
            });
            anim.start();
        }

        @Override protected void onDraw(Canvas cv) {
            float w = arc.getStrokeWidth(), r = Math.min(getWidth(), getHeight()) / 2f;
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            cv.drawCircle(cx, cy, r - w * 0.5f, fill);
            box.set(cx - r + w, cy - r + w, cx + r - w, cy + r - w);
            cv.drawArc(box, 0, 360, false, track);
            if (shown > 0.2f) cv.drawArc(box, -90, 360 * shown / 100f, false, arc);
            if (value < 0 && spade != null) {
                float q = r * 0.42f;
                dst.set(cx - q, cy - q, cx + q, cy + q);
                cv.drawBitmap(spade, null, dst, img);
                return;
            }
            if (!label) return;
            if (value < 0) {
                text.setColor(GOLD);
                text.setTextSize(r * 0.7f);
                cv.drawText("♠", cx, cy - (text.descent() + text.ascent()) / 2, text);
            } else {
                text.setColor(INK);
                text.setTextSize(r * 0.52f);
                String s = Math.round(shown) + "%";
                cv.drawText(s, cx, cy - (text.descent() + text.ascent()) / 2, text);
            }
        }
    }
}
