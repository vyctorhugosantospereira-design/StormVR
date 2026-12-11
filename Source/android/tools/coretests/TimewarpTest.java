import com.stormvr.app.core.Timewarp;

public final class TimewarpTest {
    // aparelho -> mundo para o celular DEITADO no headset olhando para o NORTE (mundo do Android: x leste, y norte, z cima)
    static float[] lookNorth(int rot) {
        float[] c = Timewarp.eyeFromDevice(rot);          // olho = C * aparelho  =>  aparelho = C^T * olho
        // direcoes do olho no mundo: direita = leste, cima = cima, tras (+z do olho) = sul
        float[][] eyeInWorld = { {1, 0, 0}, {0, 0, 1}, {0, -1, 0} };
        float[] r = new float[16]; r[15] = 1;
        for (int d = 0; d < 3; ++d)                       // eixo d do aparelho = soma_e C[e][d] * eixo e do olho
            for (int w = 0; w < 3; ++w) {
                float s = 0; for (int e = 0; e < 3; ++e) s += c[3 * e + d] * eyeInWorld[e][w];
                r[4 * w + d] = s;                          // coluna d = eixo d do aparelho em coordenadas do mundo
            }
        return r;
    }
    static Timewarp.Params params(float[] m) { Timewarp.Params p = new Timewarp.Params(); p.lens = false; p.tanH = 1; p.tanV = 1; p.m = m; return p; }

    // Copia do SensorManager.remapCoordinateSystemImpl do AOSP (o que o VrRenderer usa para cada rotacao de tela)
    static final int AXIS_X = 1, AXIS_Y = 2, AXIS_Z = 3, AXIS_MINUS_X = 0x81, AXIS_MINUS_Y = 0x82;
    static float[] remap(float[] inR, int X, int Y) {
        int Z = X ^ Y;
        int x = (X & 0x3) - 1, y = (Y & 0x3) - 1, z = (Z & 0x3) - 1;
        int axis_y = (z + 1) % 3, axis_z = (z + 2) % 3;
        if (((x ^ axis_y) | (y ^ axis_z)) != 0) Z ^= 0x80;
        boolean sx = X >= 0x80, sy = Y >= 0x80, sz = Z >= 0x80;
        float[] out = new float[16];
        for (int j = 0; j < 3; j++) {
            int off = j * 4;
            for (int i = 0; i < 3; i++) {
                if (x == i) out[off + i] = sx ? -inR[off + 0] : inR[off + 0];
                if (y == i) out[off + i] = sy ? -inR[off + 1] : inR[off + 1];
                if (z == i) out[off + i] = sz ? -inR[off + 2] : inR[off + 2];
            }
        }
        out[15] = 1;
        return out;
    }

    public static void run() {
        T.section("Timewarp");
        // a troca de eixos do Timewarp tem que ser a MESMA do SensorManager.remapCoordinateSystem usado pelo VrRenderer
        float[] rnd = Timewarp.mul4(Timewarp.axisAngle4(0.48f, 0.6f, 0.64f, 1.3f), Timewarp.axisAngle4(0, 0, 1, 0.4f));
        int[][] remapArgs = { {0, 0}, {AXIS_Y, AXIS_MINUS_X}, {AXIS_MINUS_X, AXIS_MINUS_Y}, {AXIS_MINUS_Y, AXIS_X} };
        for (int rot = 1; rot <= 3; ++rot) {
            float[] out = remap(rnd, remapArgs[rot][0], remapArgs[rot][1]);
            float[] c = Timewarp.eyeFromDevice(rot);
            for (int w = 0; w < 3; ++w) for (int e = 0; e < 3; ++e) {      // coluna e de out = R * C^T coluna e = soma_d R[w][d] C[e][d]
                float s = 0; for (int d = 0; d < 3; ++d) s += rnd[4 * w + d] * c[3 * e + d];
                T.near(out[4 * w + e], s, 1e-6, "rot " + rot + " igual ao remapCoordinateSystem [" + w + "," + e + "]");
            }
        }
        for (int rot : new int[]{1, 3}) {
            float[] r0 = lookNorth(rot);
            // sanidade: o olho olha para o norte (-z do aparelho = norte)
            T.near(-r0[4 * 1 + 2], 1, 1e-6, "rot " + rot + ": frente = norte");
            float[] same = Timewarp.deltaEye(r0, r0, rot);
            float[] id = {1,0,0,0,1,0,0,0,1};
            for (int i = 0; i < 9; ++i) T.near(same[i], id[i], 1e-6, "sem movimento = identidade [" + i + "]");
            float th = (float) Math.toRadians(10);
            // virou a cabeca para a ESQUERDA (giro positivo no eixo z do mundo, visto de cima)
            float[] rl = Timewarp.mul4(Timewarp.axisAngle4(0, 0, 1, th), r0);
            float[] s = Timewarp.sample(0.25f, 0.5f, 0, params(Timewarp.deltaEye(r0, rl, rot)));
            T.ok(s != null, "rot " + rot + ": amostra existe");
            // centro do olho esquerdo (u=0.5) deve ler a imagem mais a ESQUERDA: 0.5*(1 - tan(10)) no olho -> x = 0.25 * (1 - tan10)
            T.near(s[0], 0.5f * 0.5f * (1 - Math.tan(th)), 1e-4, "rot " + rot + ": virar para a esquerda le a imagem a esquerda (tan)");
            T.near(s[1], 0.5, 1e-4, "rot " + rot + ": sem mudanca vertical");
            // olhou para CIMA: giro em torno do eixo direita (leste = x do mundo), positivo = nariz para cima
            float[] ru = Timewarp.mul4(Timewarp.axisAngle4(1, 0, 0, th), r0);
            s = Timewarp.sample(0.75f, 0.5f, 0, params(Timewarp.deltaEye(r0, ru, rot)));
            T.near(s[1], 0.5 * (1 - Math.tan(th)), 1e-4, "rot " + rot + ": olhar para cima le a imagem mais acima");
            T.near(s[0], 0.75, 1e-4, "rot " + rot + ": olho direito continua no olho direito");
            // girar junto o mundo inteiro (recentrar / yaw do mundo) nao muda a correcao
            float[] w = Timewarp.axisAngle4(0, 0, 1, 1.1f);
            float[] a = Timewarp.deltaEye(Timewarp.mul4(w, r0), Timewarp.mul4(w, rl), rot), b = Timewarp.deltaEye(r0, rl, rot);
            for (int i = 0; i < 9; ++i) T.near(a[i], b[i], 1e-5, "independe do norte [" + i + "]");
        }
        // sem lente e sem giro: identidade
        float[] s = Timewarp.sample(0.1f, 0.3f, 0, params(new float[]{1,0,0,0,1,0,0,0,1}));
        T.near(s[0], 0.1, 1e-6, "identidade x"); T.near(s[1], 0.3, 1e-6, "identidade y");
        // giro grande (100 graus): fora da imagem = preto
        float[] r0 = lookNorth(1);
        float[] big = Timewarp.mul4(Timewarp.axisAngle4(0, 0, 1, (float) Math.toRadians(100)), r0);
        T.ok(Timewarp.sample(0.25f, 0.5f, 0, params(Timewarp.deltaEye(r0, big, 1))) == null, "virou demais: preto em vez de lixo");
        // lente: centro nao mexe, borda puxa para fora (k1 > 0); vermelho e azul separam
        Timewarp.Params p = new Timewarp.Params(); p.lens = true; p.aspect = 1; p.chroma = 0.01f;
        s = Timewarp.sample(0.25f, 0.5f, 0, p); T.near(s[0], 0.25, 1e-6, "lente: centro parado");
        float[] g = Timewarp.sample(0.25f + 0.1f, 0.5f, 0, p), rr = Timewarp.sample(0.35f, 0.5f, -1, p), bb = Timewarp.sample(0.35f, 0.5f, 1, p);
        T.ok(g[0] > 0.35f, "lente: ponto fora do centro le mais longe (barril)");
        T.ok(rr[0] < g[0] && g[0] < bb[0], "lente: vermelho < verde < azul (aberracao cromatica)");
    }

    /** Grade de pontos para comparar com o lens.h do C++ (impressa como CSV). */
    public static void dumpLens(java.io.PrintStream out) {
        float[] o = new float[2];
        for (int e = 0; e < 2; ++e) for (float u = 0; u <= 1.0001f; u += 0.125f) for (float v = 0; v <= 1.0001f; v += 0.125f) {
            Timewarp.lensDistort(e == 0, u, v, 0.02f, 0.34f, 0.55f, 0.9f, 0.01f, o);
            out.printf(java.util.Locale.ROOT, "%d,%.4f,%.4f,%.7f,%.7f%n", e, u, v, o[0], o[1]);
        }
    }

    /** Parametros fixos do teste do shader (o mesmo conjunto vai para o WebGL). */
    public static Timewarp.Params shaderParams() {
        Timewarp.Params p = new Timewarp.Params();
        p.tanH = 1.0f; p.tanV = 1.1f; p.k1 = 0.3f; p.k2 = 0.2f; p.sep = 0.02f; p.aspect = 0.95f; p.chroma = 0.012f; p.lens = true;
        float[] r0 = lookNorth(1);
        float[] r1 = Timewarp.mul4(Timewarp.axisAngle4(1, 0, 0, (float) Math.toRadians(3)), Timewarp.mul4(Timewarp.axisAngle4(0, 0, 1, (float) Math.toRadians(8)), r0));
        p.m = Timewarp.deltaEye(r0, r1, 1);
        return p;
    }

    /** JSON com os parametros + o ponto de leitura esperado de cada pixel (R: x do vermelho, G: y do verde, B: x do azul). */
    public static void dumpShader(java.io.PrintStream out, int W, int H) {
        Timewarp.Params p = shaderParams();
        StringBuilder b = new StringBuilder();
        b.append(String.format(java.util.Locale.ROOT, "{\"W\":%d,\"H\":%d,\"tan\":[%f,%f],\"lens\":[%f,%f,%f,%f],\"chroma\":%f,\"m\":[", W, H, p.tanH, p.tanV, p.k1, p.k2, p.sep, p.aspect, p.chroma));
        for (int i = 0; i < 9; ++i) b.append(i > 0 ? "," : "").append(String.format(java.util.Locale.ROOT, "%.9f", p.m[i]));
        b.append("],\"px\":[");
        for (int r = 0; r < H; ++r) for (int c = 0; c < W; ++c) {
            float x = (c + 0.5f) / W, y = (r + 0.5f) / H;
            float[] sr = Timewarp.sample(x, y, -1, p), sg = Timewarp.sample(x, y, 0, p), sb = Timewarp.sample(x, y, 1, p);
            if (r + c > 0) b.append(",");
            b.append(String.format(java.util.Locale.ROOT, "[%s,%s,%s]",
                sr == null ? "null" : String.format(java.util.Locale.ROOT, "%.6f", sr[0]),
                sg == null ? "null" : String.format(java.util.Locale.ROOT, "%.6f", sg[1]),
                sb == null ? "null" : String.format(java.util.Locale.ROOT, "%.6f", sb[0])));
        }
        b.append("]}");
        out.println(b);
    }
}
