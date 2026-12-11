import com.stormvr.app.core.ImuFusion;
import java.util.Random;

public final class ImuFusionTest {
    public static void run() {
        T.section("ImuFusion (Joy-Con)");
        ImuFusion f = new ImuFusion(); long t = 0; Random r = new Random(5);
        for (int i = 0; i < 400; ++i) { f.update(t, 0, 0, 0, 0, 0, 9.81f); t += 5_000_000; }
        float[] e = f.euler();
        T.ok(Math.abs(e[0]) < 0.5 && Math.abs(e[1]) < 0.5, "parado na mesa: nivelado (" + e[0] + ", " + e[1] + ")");
        // gira 90 graus no yaw em 1 s (giro em z, mundo z = cima)
        float w = (float) Math.toRadians(90);
        for (int i = 0; i < 200; ++i) { f.update(t, 0, 0, w, 0, 0, 9.81f); t += 5_000_000; }
        e = f.euler();
        T.near(e[2], 90, 1.5, "girou 90 graus no yaw");
        // controle inclinado 30 graus para cima (pitch): gravidade aparece no eixo x do corpo
        ImuFusion g = new ImuFusion(); t = 0;
        double p = Math.toRadians(30);
        for (int i = 0; i < 2000; ++i) { g.update(t, (float) (r.nextGaussian() * 0.01), (float) (r.nextGaussian() * 0.01), 0, (float) (-9.81 * Math.sin(p)), 0, (float) (9.81 * Math.cos(p))); t += 5_000_000; }
        e = g.euler();
        T.near(Math.abs(e[1]), 30, 1.5, "inclinacao de 30 graus medida pelo acelerometro");
        // vies do giroscopio (0,02 rad/s parado): depois de alguns segundos o yaw para de andar
        ImuFusion h = new ImuFusion(); t = 0;
        for (int i = 0; i < 2000; ++i) { h.update(t, 0, 0, 0.02f, 0, 0, 9.81f); t += 5_000_000; }   // 10 s
        float y0 = h.euler()[2];
        for (int i = 0; i < 2000; ++i) { h.update(t, 0, 0, 0.02f, 0, 0, 9.81f); t += 5_000_000; }   // +10 s
        float drift = Math.abs(h.euler()[2] - y0);
        T.ok(drift < 2.0, "vies aprendido: deriva de " + drift + " graus em 10 s (sem correcao seriam 11,5)");
        T.ok(ImuFusion.buttonBit(105) == 2 && ImuFusion.buttonBit(103) == 1 && ImuFusion.buttonBit(96) == 4 && ImuFusion.buttonBit(108) == 64, "botoes ZR/R/A/+ -> gatilho/grip/A/menu");
    }
}
