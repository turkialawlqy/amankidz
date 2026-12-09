package com.turkialawlqy.aman.net;

import java.security.SecureRandom;

/**
 * الجزء اللي نحتاجه من TweetNaCl (box = Curve25519 + XSalsa20 + Poly1305)، منقول من tweetnacl-js (Public domain).
 * يفك رسائل صفحة الجوال (tweetnacl في المتصفح) — متوافق معها بايت ببايت.
 */
public final class TweetNacl {
    private TweetNacl() {}

    public static final int PUBLIC_KEY = 32, SECRET_KEY = 32, NONCE = 24;

    /** [0] = المفتاح العام، [1] = السري */
    public static byte[][] boxKeyPair() {
        byte[] sk = new byte[32];
        new SecureRandom().nextBytes(sk);
        byte[] pk = new byte[32];
        scalarmult(pk, sk, NINE);
        return new byte[][]{pk, sk};
    }

    public static byte[] publicKeyOf(byte[] sk) {
        byte[] pk = new byte[32];
        scalarmult(pk, sk, NINE);
        return pk;
    }

    /** nacl.box.open — null لو الرسالة مو لنا أو انعبث فيها */
    public static byte[] boxOpen(byte[] box, byte[] nonce, byte[] theirPublic, byte[] mySecret) {
        if (nonce.length != 24 || theirPublic.length != 32 || mySecret.length != 32) return null;
        byte[] s = new byte[32];
        scalarmult(s, mySecret, theirPublic);
        byte[] k = new byte[32];
        core(k, new byte[16], s, SIGMA, true);
        byte[] c = new byte[16 + box.length];
        System.arraycopy(box, 0, c, 16, box.length);
        if (c.length < 32) return null;
        byte[] m = new byte[c.length];
        if (secretboxOpen(m, c, c.length, nonce, k) != 0) return null;
        byte[] out = new byte[m.length - 32];
        System.arraycopy(m, 32, out, 0, out.length);
        return out;
    }

    /** nacl.box — للاختبار وللرد المشفّر */
    public static byte[] box(byte[] msg, byte[] nonce, byte[] theirPublic, byte[] mySecret) {
        byte[] s = new byte[32];
        scalarmult(s, mySecret, theirPublic);
        byte[] k = new byte[32];
        core(k, new byte[16], s, SIGMA, true);
        byte[] m = new byte[32 + msg.length];
        System.arraycopy(msg, 0, m, 32, msg.length);
        byte[] c = new byte[m.length];
        streamXor(c, m, m.length, nonce, k);
        byte[] x = new byte[16];
        onetimeauth(x, 0, c, 32, c.length - 32, c);
        byte[] out = new byte[c.length - 16];
        System.arraycopy(x, 0, out, 0, 16);
        System.arraycopy(c, 32, out, 16, c.length - 32);
        return out;
    }

    // ------------------------------------------------------------------ salsa20

    private static final byte[] SIGMA = {101, 120, 112, 97, 110, 100, 32, 51, 50, 45, 98, 121, 116, 101, 32, 107};
    private static final byte[] NINE = new byte[32];
    static { NINE[0] = 9; }

    private static int L32(int x, int c) { return (x << c) | (x >>> (32 - c)); }

    private static int ld32(byte[] x, int i) {
        int u = x[i + 3] & 0xff;
        u = (u << 8) | (x[i + 2] & 0xff);
        u = (u << 8) | (x[i + 1] & 0xff);
        return (u << 8) | (x[i] & 0xff);
    }

    private static void st32(byte[] x, int j, int u) {
        for (int i = 0; i < 4; i++) { x[j + i] = (byte) u; u >>>= 8; }
    }

    private static void core(byte[] out, byte[] inp, byte[] k, byte[] c, boolean h) {
        int[] w = new int[16], x = new int[16], y = new int[16], t = new int[4];
        for (int i = 0; i < 4; i++) {
            x[5 * i] = ld32(c, 4 * i);
            x[1 + i] = ld32(k, 4 * i);
            x[6 + i] = ld32(inp, 4 * i);
            x[11 + i] = ld32(k, 16 + 4 * i);
        }
        System.arraycopy(x, 0, y, 0, 16);
        for (int i = 0; i < 20; i++) {
            for (int j = 0; j < 4; j++) {
                for (int m = 0; m < 4; m++) t[m] = x[(5 * j + 4 * m) % 16];
                t[1] ^= L32(t[0] + t[3], 7);
                t[2] ^= L32(t[1] + t[0], 9);
                t[3] ^= L32(t[2] + t[1], 13);
                t[0] ^= L32(t[3] + t[2], 18);
                for (int m = 0; m < 4; m++) w[4 * j + (j + m) % 4] = t[m];
            }
            System.arraycopy(w, 0, x, 0, 16);
        }
        if (h) {
            for (int i = 0; i < 16; i++) x[i] = x[i] + y[i];
            for (int i = 0; i < 4; i++) {
                x[5 * i] = x[5 * i] - ld32(c, 4 * i);
                x[6 + i] = x[6 + i] - ld32(inp, 4 * i);
            }
            for (int i = 0; i < 4; i++) {
                st32(out, 4 * i, x[5 * i]);
                st32(out, 16 + 4 * i, x[6 + i]);
            }
        } else {
            for (int i = 0; i < 16; i++) st32(out, 4 * i, x[i] + y[i]);
        }
    }

    private static void salsaXor(byte[] c, int cpos, byte[] m, int mpos, int b, byte[] n, int noff, byte[] k) {
        byte[] z = new byte[16], x = new byte[64];
        if (b == 0) return;
        System.arraycopy(n, noff, z, 0, 8);
        while (b >= 64) {
            core(x, z, k, SIGMA, false);
            for (int i = 0; i < 64; i++) c[cpos + i] = (byte) ((m != null ? m[mpos + i] : 0) ^ x[i]);
            int u = 1;
            for (int i = 8; i < 16; i++) {
                u = u + (z[i] & 0xff);
                z[i] = (byte) u;
                u >>>= 8;
            }
            b -= 64;
            cpos += 64;
            if (m != null) mpos += 64;
        }
        if (b > 0) {
            core(x, z, k, SIGMA, false);
            for (int i = 0; i < b; i++) c[cpos + i] = (byte) ((m != null ? m[mpos + i] : 0) ^ x[i]);
        }
    }

    private static void streamXor(byte[] c, byte[] m, int d, byte[] n, byte[] k) {
        byte[] s = new byte[32];
        core(s, n, k, SIGMA, true);
        salsaXor(c, 0, m, 0, d, n, 16, s);
    }

    // ------------------------------------------------------------------ poly1305

    private static void add1305(int[] h, int[] c) {
        int u = 0;
        for (int j = 0; j < 17; j++) {
            u = u + h[j] + c[j];
            h[j] = u & 255;
            u >>>= 8;
        }
    }

    private static final int[] MINUSP = {5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 252};

    private static void onetimeauth(byte[] out, int outpos, byte[] m, int mpos, int n, byte[] k) {
        int[] x = new int[17], r = new int[17], h = new int[17], c = new int[17], g = new int[17];
        for (int j = 0; j < 16; j++) r[j] = k[j] & 0xff;
        r[3] &= 15; r[4] &= 252; r[7] &= 15; r[8] &= 252; r[11] &= 15; r[12] &= 252; r[15] &= 15;
        while (n > 0) {
            for (int j = 0; j < 17; j++) c[j] = 0;
            int j;
            for (j = 0; (j < 16) && (j < n); ++j) c[j] = m[mpos + j] & 0xff;
            c[j] = 1;
            mpos += j; n -= j;
            add1305(h, c);
            for (int i = 0; i < 17; i++) {
                x[i] = 0;
                for (j = 0; j < 17; j++) x[i] = x[i] + h[j] * ((j <= i) ? r[i - j] : 320 * r[i + 17 - j]);
            }
            System.arraycopy(x, 0, h, 0, 17);
            int u = 0;
            for (j = 0; j < 16; j++) {
                u = u + h[j];
                h[j] = u & 255;
                u >>>= 8;
            }
            u = u + h[16]; h[16] = u & 3;
            u = 5 * (u >>> 2);
            for (j = 0; j < 16; j++) {
                u = u + h[j];
                h[j] = u & 255;
                u >>>= 8;
            }
            u = u + h[16]; h[16] = u;
        }
        System.arraycopy(h, 0, g, 0, 17);
        add1305(h, MINUSP);
        int s = -(h[16] >>> 7);
        for (int j = 0; j < 17; j++) h[j] ^= s & (g[j] ^ h[j]);
        for (int j = 0; j < 16; j++) c[j] = k[j + 16] & 0xff;
        c[16] = 0;
        add1305(h, c);
        for (int j = 0; j < 16; j++) out[outpos + j] = (byte) h[j];
    }

    private static int secretboxOpen(byte[] m, byte[] c, int d, byte[] n, byte[] k) {
        byte[] x = new byte[32];
        if (d < 32) return -1;
        byte[] s = new byte[32];
        core(s, n, k, SIGMA, true);
        salsaXor(x, 0, null, 0, 32, n, 16, s);
        byte[] tag = new byte[16];
        onetimeauth(tag, 0, c, 32, d - 32, x);
        int diff = 0;
        for (int i = 0; i < 16; i++) diff |= (tag[i] ^ c[16 + i]) & 0xff;
        if (diff != 0) return -1;
        streamXor(m, c, d, n, k);
        for (int i = 0; i < 32; i++) m[i] = 0;
        return 0;
    }

    // ------------------------------------------------------------------ curve25519

    private static long[] gf() { return new long[16]; }
    private static final long[] _121665 = {0xdb41, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};

    private static void car25519(long[] o, int off) {
        for (int i = 0; i < 16; i++) {
            o[off + i] += 65536;
            long c = Math.floorDiv(o[off + i], 65536L);
            o[off + (i + 1) * (i < 15 ? 1 : 0)] += c - 1 + 37 * (c - 1) * (i == 15 ? 1 : 0);
            o[off + i] -= c * 65536;
        }
    }

    private static void sel25519(long[] p, long[] q, int b) {
        long c = ~(b - 1);
        for (int i = 0; i < 16; i++) {
            long t = c & (p[i] ^ q[i]);
            p[i] ^= t;
            q[i] ^= t;
        }
    }

    private static void pack25519(byte[] o, long[] n, int noff) {
        long[] m = gf(), t = gf();
        for (int i = 0; i < 16; i++) t[i] = n[noff + i];
        car25519(t, 0); car25519(t, 0); car25519(t, 0);
        for (int j = 0; j < 2; j++) {
            m[0] = t[0] - 0xffed;
            for (int i = 1; i < 15; i++) {
                m[i] = t[i] - 0xffff - ((m[i - 1] >> 16) & 1);
                m[i - 1] &= 0xffff;
            }
            m[15] = t[15] - 0x7fff - ((m[14] >> 16) & 1);
            int b = (int) ((m[15] >> 16) & 1);
            m[14] &= 0xffff;
            sel25519(t, m, 1 - b);
        }
        for (int i = 0; i < 16; i++) {
            o[2 * i] = (byte) (t[i] & 0xff);
            o[2 * i + 1] = (byte) (t[i] >> 8);
        }
    }

    private static void unpack25519(long[] o, byte[] n) {
        for (int i = 0; i < 16; i++) o[i] = (n[2 * i] & 0xff) + ((long) (n[2 * i + 1] & 0xff) << 8);
        o[15] &= 0x7fff;
    }

    private static void A(long[] o, long[] a, long[] b) { for (int i = 0; i < 16; i++) o[i] = a[i] + b[i]; }
    private static void Z(long[] o, long[] a, long[] b) { for (int i = 0; i < 16; i++) o[i] = a[i] - b[i]; }

    private static void M(long[] o, int ooff, long[] a, int aoff, long[] b, int boff) {
        long[] t = new long[31];
        for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++) t[i + j] += a[aoff + i] * b[boff + j];
        for (int i = 0; i < 15; i++) t[i] += 38 * t[i + 16];
        for (int i = 0; i < 16; i++) o[ooff + i] = t[i];
        car25519(o, ooff);
        car25519(o, ooff);
    }
    private static void M(long[] o, long[] a, long[] b) { M(o, 0, a, 0, b, 0); }
    private static void S(long[] o, long[] a) { M(o, 0, a, 0, a, 0); }

    private static void inv25519(long[] o, int ooff, long[] in, int ioff) {
        long[] c = gf();
        for (int a = 0; a < 16; a++) c[a] = in[ioff + a];
        for (int a = 253; a >= 0; a--) {
            M(c, 0, c, 0, c, 0);
            if (a != 2 && a != 4) M(c, 0, c, 0, in, ioff);
        }
        for (int a = 0; a < 16; a++) o[ooff + a] = c[a];
    }

    private static void scalarmult(byte[] q, byte[] n, byte[] p) {
        byte[] z = new byte[32];
        long[] x = new long[80];
        long[] a = gf(), b = gf(), c = gf(), d = gf(), e = gf(), f = gf();
        for (int i = 0; i < 31; i++) z[i] = n[i];
        z[31] = (byte) ((n[31] & 127) | 64);
        z[0] &= (byte) 248;
        long[] xp = gf();
        unpack25519(xp, p);
        System.arraycopy(xp, 0, x, 0, 16);
        for (int i = 0; i < 16; i++) { b[i] = x[i]; d[i] = a[i] = c[i] = 0; }
        a[0] = d[0] = 1;
        for (int i = 254; i >= 0; --i) {
            int r = ((z[i >>> 3] & 0xff) >>> (i & 7)) & 1;
            sel25519(a, b, r);
            sel25519(c, d, r);
            A(e, a, c);
            Z(a, a, c);
            A(c, b, d);
            Z(b, b, d);
            S(d, e);
            S(f, a);
            M(a, c, a);
            M(c, b, e);
            A(e, a, c);
            Z(a, a, c);
            S(b, a);
            Z(c, d, f);
            M(a, c, _121665);
            A(a, a, d);
            M(c, c, a);
            M(a, d, f);
            M(d, 0, b, 0, x, 0);
            S(b, e);
            sel25519(a, b, r);
            sel25519(c, d, r);
        }
        for (int i = 0; i < 16; i++) {
            x[i + 16] = a[i];
            x[i + 32] = c[i];
            x[i + 48] = b[i];
            x[i + 64] = d[i];
        }
        inv25519(x, 32, x, 32);
        M(x, 16, x, 16, x, 32);
        pack25519(q, x, 16);
    }
}
