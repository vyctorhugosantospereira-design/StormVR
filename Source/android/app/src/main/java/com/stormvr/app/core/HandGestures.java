package com.stormvr.app.core;

/**
 * Gestos das mãos rastreadas pela câmera (21 pontos do MediaPipe, 63 floats x,y,z), para jogar SEM controle:
 *  - pinça (polegar + indicador) = gatilho (já existia no HandTracker);
 *  - MÃO FECHADA (soco) = grip (pegar objetos).
 * Mão fechada: as pontas dos dedos ficam mais perto do pulso do que as juntas da base (MCP). Usa razões de distância,
 * então não depende do tamanho da mão nem da distância até a câmera. Tem histerese para não "piscar".
 * Java puro (testado no PC).
 */
public final class HandGestures {
    // pontos do MediaPipe: 0 pulso; (base, ponta) de indicador, médio, anelar e mindinho
    private static final int[][] FINGERS = { { 5, 8 }, { 9, 12 }, { 13, 16 }, { 17, 20 } };
    /** Dedo conta como DOBRADO se ponta-pulso < base-pulso * CURLED; como ESTICADO se > base-pulso * EXTENDED. */
    public static final float CURLED = 1.10f;
    public static final float EXTENDED = 1.45f;

    private final boolean[] fist = new boolean[2];
    private final int[] onCount = new int[2];
    private final int[] offCount = new int[2];
    /** Quadros seguidos exigidos para ligar/desligar (evita um quadro ruim apertar o grip). */
    public int framesOn = 2, framesOff = 2;

    private static float dist(float[] p, int a, int b) {
        final float dx = p[3 * a] - p[3 * b], dy = p[3 * a + 1] - p[3 * b + 1], dz = p[3 * a + 2] - p[3 * b + 2];
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Razão ponta-pulso / base-pulso de cada um dos 4 dedos (sem o polegar). */
    public static float[] curlRatios(float[] pts) {
        final float[] r = new float[4];
        for (int i = 0; i < 4; ++i) {
            final float base = Math.max(1e-6f, dist(pts, 0, FINGERS[i][0]));
            r[i] = dist(pts, 0, FINGERS[i][1]) / base;
        }
        return r;
    }

    /** Quantos dedos estão dobrados / esticados neste quadro. */
    public static int countCurled(float[] pts) { int n = 0; for (float r : curlRatios(pts)) if (r < CURLED) n++; return n; }
    public static int countExtended(float[] pts) { int n = 0; for (float r : curlRatios(pts)) if (r > EXTENDED) n++; return n; }

    /**
     * Atualiza a mão [h] (0 = esquerda, 1 = direita) com o quadro [pts] (ou null = mão não vista) e devolve se está FECHADA.
     * Liga com 3+ dedos dobrados; desliga com 2+ dedos esticados (entre os dois limites mantém o estado).
     */
    public boolean update(int h, float[] pts) {
        if (pts == null || pts.length < 63) { fist[h] = false; onCount[h] = 0; offCount[h] = 0; return false; }
        if (!fist[h]) {
            onCount[h] = countCurled(pts) >= 3 ? onCount[h] + 1 : 0;
            if (onCount[h] >= framesOn) { fist[h] = true; offCount[h] = 0; }
        } else {
            offCount[h] = countExtended(pts) >= 2 ? offCount[h] + 1 : 0;
            if (offCount[h] >= framesOff) { fist[h] = false; onCount[h] = 0; }
        }
        return fist[h];
    }

    public boolean isFist(int h) { return fist[h]; }
}
