import com.stormvr.app.core.HandGestures;
import java.util.Random;

public final class HandGesturesTest {
    /** Mao sintetica: pulso na origem, dedos para +y. curl 0 = esticada, 1 = fechada (ponta volta para a palma). */
    static float[] hand(float curl, float scale, double yawRad, Random rnd, float noise) {
        float[] p = new float[63];
        float[] baseX = {0.03f, 0.01f, -0.01f, -0.03f};
        int[][] f = {{5,6,7,8},{9,10,11,12},{13,14,15,16},{17,18,19,20}};
        for (int i = 0; i < 4; ++i) {
            float bx = baseX[i], by = 0.09f;
            set(p, f[i][0], bx, by, 0);
            // falanges de 4, 3, 2.5 cm; o angulo de cada junta vai de 0 (reta) a ~100 graus (dobrada)
            double a = 0; float x = bx, y = by, z = 0; float[] len = {0.04f, 0.03f, 0.025f};
            for (int k = 0; k < 3; ++k) {
                a += curl * Math.toRadians(100);
                y += (float) (len[k] * Math.cos(a)); z += (float) (len[k] * Math.sin(a));
                set(p, f[i][k + 1], x, y, z);
            }
        }
        set(p, 0, 0, 0, 0);
        for (int j = 1; j <= 4; ++j) set(p, j, 0.04f + 0.01f * j, 0.02f * j, 0.01f);   // polegar
        double c = Math.cos(yawRad), s = Math.sin(yawRad);
        for (int i = 0; i < 21; ++i) {
            float x = p[3*i], y = p[3*i+1], z = p[3*i+2];
            p[3*i] = (float) ((x * c - z * s) * scale) + 0.3f + (float) (rnd.nextGaussian() * noise);
            p[3*i+1] = y * scale - 0.2f + (float) (rnd.nextGaussian() * noise);
            p[3*i+2] = (float) ((x * s + z * c) * scale) - 0.4f + (float) (rnd.nextGaussian() * noise);
        }
        return p;
    }
    static void set(float[] p, int i, float x, float y, float z) { p[3*i] = x; p[3*i+1] = y; p[3*i+2] = z; }

    public static void run() {
        T.section("HandGestures");
        Random r = new Random(1);
        T.ok(HandGestures.countExtended(hand(0, 1, 0, r, 0)) == 4, "mao aberta: 4 dedos esticados");
        T.ok(HandGestures.countCurled(hand(1, 1, 0, r, 0)) == 4, "mao fechada: 4 dedos dobrados");
        T.ok(HandGestures.countCurled(hand(0, 1, 0, r, 0)) == 0, "mao aberta: nenhum dobrado");
        // independe do tamanho e do giro
        T.ok(HandGestures.countCurled(hand(1, 0.7f, 1.2, r, 0)) == 4, "fechada pequena e girada");
        T.ok(HandGestures.countExtended(hand(0, 1.3f, -2.0, r, 0)) == 4, "aberta grande e girada");
        // histerese + quadros seguidos
        HandGestures g = new HandGestures();
        T.ok(!g.update(1, hand(1, 1, 0, r, 0.002f)), "1 quadro fechado ainda nao liga");
        T.ok(g.update(1, hand(1, 1, 0, r, 0.002f)), "2 quadros fechados ligam");
        T.ok(g.update(1, hand(0.45f, 1, 0, r, 0.002f)), "meio fechada mantem (histerese)");
        T.ok(g.update(1, hand(0, 1, 0, r, 0.002f)), "1 quadro aberto ainda mantem");
        T.ok(!g.update(1, hand(0, 1, 0, r, 0.002f)), "2 quadros abertos desligam");
        T.ok(!g.update(1, null), "sem mao = solto");
        T.ok(!g.isFist(0), "a outra mao nao foi afetada");
        // ruido realista (3 mm) com a mao aberta nunca liga
        HandGestures g2 = new HandGestures(); boolean any = false;
        for (int i = 0; i < 500; ++i) any |= g2.update(0, hand(0.15f, 1, i * 0.01, r, 0.003f));
        T.ok(!any, "mao aberta com ruido nunca vira soco (500 quadros)");
        HandGestures g3 = new HandGestures(); int on = 0;
        for (int i = 0; i < 500; ++i) if (g3.update(0, hand(0.95f, 1, i * 0.01, r, 0.003f))) on++;
        T.ok(on >= 498, "soco com ruido fica ligado (" + on + "/500)");
    }
}
