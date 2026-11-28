package com.mins.holdem;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** PC 시험: java tools/ReaderTest 화면.png [dump 라벨7자 무늬7자] — 카드·상대 인원·승률 출력 */
public class ReaderTest {
    public static void main(String[] a) throws Exception {
        BufferedImage im = ImageIO.read(new File(a[0]));
        int w = im.getWidth(), h = im.getHeight();
        int[] px = im.getRGB(0, 0, w, h, null, 0, w);
        Reader.Pix p = new Reader.Pix() {
            public int w() { return w; }
            public int h() { return h; }
            public int rgb(int x, int y) { return px[y * w + x]; }
        };
        Reader rd = new Reader();
        long t = System.nanoTime();
        Reader.Result r = rd.read(p);
        System.out.printf("읽기 %.1fms, 상대 %d명%n", (System.nanoTime() - t) / 1e6, r.opponents);
        Reader.Slot[] all = {r.hand[0], r.hand[1], r.board[0], r.board[1], r.board[2], r.board[3], r.board[4]};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            Reader.Slot s = all[i];
            sb.append(s.present ? s.label() : "--").append(' ');
            if (a.length > 2 && s.present) {
                System.out.println("R " + Reader.encode(a[2].charAt(i), s.rankSig));
                if (s.suitSig != null) System.out.println("S " + Reader.encode(a[3].charAt(i), s.suitSig));
            }
            if (s.present && s.rankSig != null) {
                Reader.Tpl b = Reader.best(rd.ranks, s.rankSig);
                if (b != null) System.out.printf("  #%d 가장 가까운 %c 거리 %.3f%n", i, b.rank, Reader.dist(b.sig, s.rankSig));
            }
        }
        System.out.println(sb);
        if (r.hand[0].card() >= 0 && r.hand[1].card() >= 0) {
            int nb = 0; for (Reader.Slot s : r.board) if (s.card() >= 0) nb++;
            int[] hole = {r.hand[0].card(), r.hand[1].card()}, board = new int[nb];
            int k = 0; for (Reader.Slot s : r.board) if (s.card() >= 0) board[k++] = s.card();
            t = System.nanoTime();
            double eq = Eval.equity(hole, board, Math.max(1, r.opponents), 20000, new Random(1));
            System.out.printf("승률 %.1f%% (%.0fms)%n", eq * 100, (System.nanoTime() - t) / 1e6);
        }
    }
}
