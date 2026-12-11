package com.stormvr.app.core;

/**
 * REPROJEÇÃO (timewarp de rotação) + LENTE feitas no celular, para o modo SteamVR.
 *
 * Problema: entre o celular mandar a pose da cabeça e a imagem do PC aparecer passam ~40-80 ms (Wi-Fi, render, codificação,
 * decodificação). Virar a cabeça nesse meio tempo deixa a imagem "atrasada" = enjoo.
 * Solução: cada quadro do PC foi desenhado com a orientação de um instante conhecido (t_img). Na hora de mostrar, o celular
 * tem uma orientação mais nova (t_tela). Gira-se a imagem pela diferença entre as duas — o mundo fica parado mesmo com o
 * vídeo atrasado, e quadros perdidos não "travam" a cabeça.
 * Para isso o PC manda os olhos SEM distorção (hmd_phone_lens) e o celular faz lente + giro num único shader.
 *
 * Esta classe é Java puro (testada no PC) e é a referência exata do shader (TIMEWARP_FS no VrRenderer):
 * os testes comparam [sample] com o resultado do shader rodando de verdade (WebGL/SwiftShader).
 */
public final class Timewarp {
    private Timewarp() {}

    /**
     * Matriz (3x3, coluna-major, pronta para glUniformMatrix3fv) que leva uma direção do olho NA TELA (orientação nova) para
     * a direção do olho NA IMAGEM (orientação com que o PC desenhou).
     * [rImg]/[rDisp] = matrizes 4x4 do SensorManager.getRotationMatrixFromVector (linha-major, aparelho -> mundo).
     * [surfaceRotation] = Surface.ROTATION_* da tela (a Sala VR fica deitada: 1 ou 3).
     */
    public static float[] deltaEye(float[] rImg, float[] rDisp, int surfaceRotation) {
        // M_aparelho = R_img^T * R_tela  (direção no aparelho da tela -> mundo -> aparelho da imagem)
        final float[] md = new float[9];
        for (int i = 0; i < 3; ++i)
            for (int j = 0; j < 3; ++j) {
                float acc = 0f;
                for (int k = 0; k < 3; ++k) acc += rImg[4 * k + i] * rDisp[4 * k + j];
                md[3 * i + j] = acc;                                   // linha-major
            }
        // eixos do olho (x direita, y cima, z para trás) a partir dos eixos do aparelho, conforme a tela está deitada
        final float[] c = eyeFromDevice(surfaceRotation);              // linha-major: olho = C * aparelho
        final float[] t = mul3(c, md);
        final float[] me = mul3(t, transpose3(c));                     // M_olho = C M C^T
        return transpose3(me);                                         // coluna-major para o GL
    }

    /** Mesma troca de eixos do SensorManager.remapCoordinateSystem usada pelo VrRenderer para cada rotação de tela. */
    public static float[] eyeFromDevice(int surfaceRotation) {
        switch (surfaceRotation & 3) {
            // ROTATION_90 (aparelho girado 90 graus anti-horário, topo para a esquerda): remap(AXIS_Y, AXIS_MINUS_X) => olho x = -aparelho y, olho y = aparelho x
            case 1: return new float[] { 0, -1, 0,  1, 0, 0,  0, 0, 1 };
            // ROTATION_270: remap(AXIS_MINUS_Y, AXIS_X) => olho x = aparelho y, olho y = -aparelho x
            case 3: return new float[] { 0, 1, 0,  -1, 0, 0,  0, 0, 1 };
            case 2: return new float[] { -1, 0, 0,  0, -1, 0,  0, 0, 1 };
            default: return new float[] { 1, 0, 0,  0, 1, 0,  0, 0, 1 };
        }
    }

    static float[] mul3(float[] a, float[] b) {
        final float[] r = new float[9];
        for (int i = 0; i < 3; ++i) for (int j = 0; j < 3; ++j) {
            float s = 0f; for (int k = 0; k < 3; ++k) s += a[3 * i + k] * b[3 * k + j]; r[3 * i + j] = s;
        }
        return r;
    }
    static float[] transpose3(float[] a) { return new float[] { a[0], a[3], a[6], a[1], a[4], a[7], a[2], a[5], a[8] }; }

    /** Parâmetros do shader (os mesmos uniforms). */
    public static final class Params {
        public float tanH = 1f, tanV = 1f;          // tangente da metade do FOV de cada olho (o que o PC desenhou)
        public float k1 = 0.34f, k2 = 0.55f, sep = 0f;
        public float aspect = 1f;                   // largura/altura de UM olho
        public float chroma = 0f;                   // correção de cor da lente: vermelho usa -chroma, azul +chroma
        public boolean lens = true;                 // false = sem distorção (só o giro)
        public float[] m = { 1, 0, 0, 0, 1, 0, 0, 0, 1 };   // deltaEye (coluna-major)
    }

    /**
     * Para um ponto da TELA do celular (x,y em 0..1 no retângulo dos dois olhos, y para baixo) e um canal de cor
     * (-1 vermelho, 0 verde, +1 azul), devolve onde ler o quadro do vídeo (0..1, y para baixo) ou null = preto.
     * É a conta exata do shader TIMEWARP_FS.
     */
    public static float[] sample(float x, float y, int channel, Params p) {
        final boolean left = x < 0.5f;
        final float u = left ? x * 2f : x * 2f - 1f;
        float su = u, sv = y;
        if (p.lens) {
            final float[] o = new float[2];
            lensDistort(left, u, y, p.sep, p.k1, p.k2, p.aspect, channel * p.chroma, o);
            su = o[0]; sv = o[1];
        }
        // ponto da imagem do PC (antes da correção) -> direção no olho
        final float dx = (2f * su - 1f) * p.tanH, dy = (1f - 2f * sv) * p.tanV, dz = -1f;
        final float[] m = p.m;                     // coluna-major
        final float ix = m[0] * dx + m[3] * dy + m[6] * dz;
        final float iy = m[1] * dx + m[4] * dy + m[7] * dz;
        final float iz = m[2] * dx + m[5] * dy + m[8] * dz;
        if (iz > -1e-4f) return null;
        final float qu = 0.5f * (ix / -iz / p.tanH + 1f);
        final float qv = 0.5f * (1f - iy / -iz / p.tanV);
        if (qu < 0f || qu > 1f || qv < 0f || qv > 1f) return null;
        return new float[] { (left ? 0f : 0.5f) + qu * 0.5f, qv };
    }

    /** Cópia exata de lens::Distort (pc_driver/common/lens.h). */
    public static void lensDistort(boolean leftEye, float u0, float v, float sep, float k1, float k2, float aspect, float chroma, float[] out) {
        final float u = u0 + (leftEye ? sep : -sep);
        final float px = (u - 0.5f) * 2f * aspect, py = (v - 0.5f) * 2f;
        final float r2 = px * px + py * py;
        final float sc = (1f + k1 * r2 + k2 * r2 * r2) * (1f + chroma);
        out[0] = 0.5f + (u - 0.5f) * sc;
        out[1] = 0.5f + (v - 0.5f) * sc;
    }

    /** Matriz de rotação de [angRad] em torno do eixo (ax,ay,az) unitário, linha-major 4x4 (formato do SensorManager). */
    public static float[] axisAngle4(float ax, float ay, float az, float angRad) {
        final float c = (float) Math.cos(angRad), s = (float) Math.sin(angRad), t = 1f - c;
        return new float[] {
            t * ax * ax + c,      t * ax * ay - s * az, t * ax * az + s * ay, 0,
            t * ax * ay + s * az, t * ay * ay + c,      t * ay * az - s * ax, 0,
            t * ax * az - s * ay, t * ay * az + s * ax, t * az * az + c,      0,
            0, 0, 0, 1 };
    }

    /** Produto de duas rotações 4x4 linha-major (a * b). */
    public static float[] mul4(float[] a, float[] b) {
        final float[] r = new float[16];
        for (int i = 0; i < 4; ++i) for (int j = 0; j < 4; ++j) {
            float s = 0f; for (int k = 0; k < 4; ++k) s += a[4 * i + k] * b[4 * k + j]; r[4 * i + j] = s;
        }
        return r;
    }
}
