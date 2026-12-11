import com.stormvr.app.core.CamGeom;

public final class CamGeomTest {
    // giro HORARIO independente (sensor -> em pe), para conferir a inversa usada no codigo
    static float[] sensorToUpright(float u, float v, int rot) {
        switch (rot) { case 90: return new float[]{1 - v, u}; case 180: return new float[]{1 - u, 1 - v}; case 270: return new float[]{v, 1 - u}; default: return new float[]{u, v}; }
    }
    public static void run() {
        T.section("CamGeom");
        T.ok(CamGeom.uprightRotation(90, 90) == 0, "sensor 90 + tela 90 = 0");
        T.ok(CamGeom.uprightRotation(90, 270) == 180, "sensor 90 + tela 270 = 180");
        T.ok(CamGeom.uprightRotation(90, 0) == 90, "retrato = 90");
        float[] o = new float[2];
        for (int rot : new int[]{0, 90, 180, 270}) {
            for (float u = 0; u <= 1; u += 0.25f) for (float v = 0; v <= 1; v += 0.25f) {
                float[] up = sensorToUpright(u, v, rot);
                CamGeom.uprightToSensor(up[0], up[1], rot, o);
                T.ok(Math.abs(o[0] - u) < 1e-6 && Math.abs(o[1] - v) < 1e-6, "ida e volta rot " + rot);
            }
        }
        // rot 0, mesma proporcao: cantos (s,t) = (0,0) (1,0) (0,1) (1,1) (t para cima)
        float[] uv = CamGeom.backgroundUv(640, 480, 0, 640f / 480f, null);
        float[] exp = {0, 0, 1, 0, 0, 1, 1, 1};
        for (int i = 0; i < 8; ++i) T.near(uv[i], exp[i], 1e-6, "uv rot0 [" + i + "]");
        // olho 1:1 com imagem 4:3: corta as laterais (s de 0.125 a 0.875)
        uv = CamGeom.backgroundUv(640, 480, 0, 1f, null);
        T.near(uv[0], 0.125, 1e-6, "recorte lateral esquerdo"); T.near(uv[2], 0.875, 1e-6, "recorte lateral direito");
        // matriz do SurfaceTexture com espelho vertical (caso comum): t -> 1 - t
        float[] flip = {1,0,0,0, 0,-1,0,0, 0,0,1,0, 0,1,0,1};
        uv = CamGeom.backgroundUv(640, 480, 0, 640f / 480f, flip);
        T.near(uv[1], 1, 1e-6, "flip: canto de baixo vira t=1");
        // projecao: o campo de visao mostrado tem que ser o do recorte. 640x480, f=500, olho 4:3 -> tanH = 320/500, tanV = 240/500
        float[] p = CamGeom.backgroundProjection(640, 480, 500, 500, 0, 640f / 480f, 0.05f, 60f);
        T.near(1 / p[0], 320.0 / 500, 1e-6, "tanH"); T.near(1 / p[5], 240.0 / 500, 1e-6, "tanV");
        // girado 90 (retrato): imagem em pe 480x640; olho 1:1 corta em cima/embaixo -> visivel 480x480
        p = CamGeom.backgroundProjection(640, 480, 500, 520, 90, 1f, 0.05f, 60f);
        T.near(1 / p[0], 240.0 / 520, 1e-6, "rot90 usa fy no eixo horizontal"); T.near(1 / p[5], 240.0 / 500, 1e-6, "rot90 tanV");
        // pixel no canto do recorte deve projetar exatamente na borda (NDC = 1)
        float tanH = 1 / p[0]; T.near((240.0 / 520) / tanH, 1.0, 1e-6, "borda do recorte = borda da tela");
        // intrinsecos: matriz ativa 4000x3000 com fx 3000 -> saida 640x480 = fx 480
        float[] k = CamGeom.intrinsicsFor(640, 480, new float[]{3000, 3000, 2000, 1500, 0}, 4000, 3000, 0, 0, 0);
        T.near(k[0], 480, 1e-3, "fx escalado"); T.near(k[2], 320, 1e-3, "cx escalado");
        // saida 16:9 de sensor 4:3: recorte vertical; cx/cy continuam no centro
        k = CamGeom.intrinsicsFor(1280, 720, new float[]{3000, 3000, 2000, 1500, 0}, 4000, 3000, 0, 0, 0);
        T.near(k[0], 960, 1e-3, "fx 16:9"); T.near(k[3], 360, 1e-3, "cy 16:9");
        // sem calibracao: 4,7 mm em sensor 6,4 mm de largura
        k = CamGeom.intrinsicsFor(640, 480, null, 4000, 3000, 4.7f, 6.4f, 4.8f);
        T.near(k[0], 4.7 / 6.4 * 640, 1e-2, "fx pela focal em mm");
        int[] s = CamGeom.pickSize(new int[]{1920,1080, 1280,960, 640,480, 800,600, 320,240}, 4f / 3f, 640L * 480);
        T.ok(s != null && s[0] == 640 && s[1] == 480, "pickSize 640x480");
        s = CamGeom.pickSize(new int[]{1920,1080, 1280,720}, 4f / 3f, 640L * 480);
        T.ok(s != null && s[0] == 1280, "pickSize sem 4:3 cai para o mais proximo em area");
    }
}
