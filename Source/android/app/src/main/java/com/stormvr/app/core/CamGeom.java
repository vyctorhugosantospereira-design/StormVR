package com.stormvr.app.core;

/**
 * Geometria da câmera SEM ARCore (plano B da Camera2): rotação para a imagem ficar "em pé", recorte central para caber no olho,
 * coordenadas de textura do fundo (passthrough) e a projeção que casa com esse recorte. Java puro (sem Android) para ser testado no PC.
 *
 * Convenções:
 *  - imagem do sensor: largura w, altura h, (u,v) em 0..1 com v = 0 na PRIMEIRA linha do buffer;
 *  - rotação "rot" (0/90/180/270, sentido horário) leva a imagem do sensor para a orientação da tela;
 *  - cantos do quadrado em tela cheia na ordem (-1,-1) (1,-1) (-1,1) (1,1) (NDC, y para cima), igual ao bgPosBuf do VrRenderer.
 */
public final class CamGeom {
    private CamGeom() {}

    /** Rotação horária que deixa a imagem da câmera traseira em pé para a rotação de tela [displayDeg] (0/90/180/270). */
    public static int uprightRotation(int sensorOrientation, int displayDeg) {
        return ((sensorOrientation - displayDeg) % 360 + 360) % 360;
    }

    /** Converte Surface.ROTATION_* (0..3) em graus. */
    public static int surfaceRotationToDeg(int surfaceRotation) {
        switch (surfaceRotation & 3) { case 1: return 90; case 2: return 180; case 3: return 270; default: return 0; }
    }

    /** Tamanho da imagem depois de girada: [largura, altura] em pixels. */
    public static int[] uprightSize(int w, int h, int rot) {
        return (rot == 90 || rot == 270) ? new int[] { h, w } : new int[] { w, h };
    }

    /**
     * Ponto (x,y) da imagem EM PÉ (0..1, y para baixo) -> ponto (u,v) da imagem do sensor (0..1, v para baixo).
     * A imagem em pé é a do sensor girada [rot] graus no sentido horário.
     */
    public static void uprightToSensor(float x, float y, int rot, float[] out) {
        switch (rot) {
            case 90:  out[0] = y;      out[1] = 1f - x; break;   // giro horário de 90: coluna da direita do sensor vira o topo? (testado)
            case 180: out[0] = 1f - x; out[1] = 1f - y; break;
            case 270: out[0] = 1f - y; out[1] = x;      break;
            default:  out[0] = x;      out[1] = y;      break;
        }
    }

    /** Fração visível (largura, altura) da imagem em pé quando recortada no centro para a proporção [aspect] (= largura/altura do olho). */
    public static float[] cropFraction(int uprightW, int uprightH, float aspect) {
        final float a = (float) uprightW / Math.max(1, uprightH);
        if (a > aspect) return new float[] { aspect / a, 1f };   // imagem mais larga: corta as laterais
        return new float[] { 1f, a / aspect };                    // imagem mais alta: corta em cima/embaixo
    }

    /**
     * Coordenadas de textura (8 floats, ordem dos cantos acima) para desenhar a câmera em tela cheia num olho de proporção [aspect].
     * [st] = matriz de SurfaceTexture.getTransformMatrix (coluna-major 4x4) ou null para identidade.
     * A textura usa (s,t) com t = 0 na ÚLTIMA linha do buffer (convenção do GL), por isso t = 1 - v antes de aplicar [st].
     */
    public static float[] backgroundUv(int sensorW, int sensorH, int rot, float aspect, float[] st) {
        final int[] up = uprightSize(sensorW, sensorH, rot);
        final float[] cf = cropFraction(up[0], up[1], aspect);
        final float[] ndc = { -1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f };
        final float[] out = new float[8];
        final float[] uv = new float[2];
        for (int i = 0; i < 4; ++i) {
            final float nx = ndc[2 * i], ny = ndc[2 * i + 1];
            final float x = 0.5f + 0.5f * nx * cf[0];
            final float y = 0.5f - 0.5f * ny * cf[1];            // NDC y para cima -> imagem y para baixo
            uprightToSensor(x, y, rot, uv);
            float s = uv[0], t = 1f - uv[1];
            if (st != null) {
                final float s2 = st[0] * s + st[4] * t + st[12];
                final float t2 = st[1] * s + st[5] * t + st[13];
                s = s2; t = t2;
            }
            out[2 * i] = s; out[2 * i + 1] = t;
        }
        return out;
    }

    /**
     * Projeção (coluna-major 4x4, igual a Matrix.perspectiveM) que mostra o mundo com o MESMO campo de visão do recorte da câmera.
     * [fxPix]/[fyPix] = distância focal em pixels da imagem do SENSOR (eixos do sensor). Com rot 90/270 os eixos trocam.
     */
    public static float[] backgroundProjection(int sensorW, int sensorH, float fxPix, float fyPix, int rot, float aspect, float near, float far) {
        final int[] up = uprightSize(sensorW, sensorH, rot);
        final boolean swap = rot == 90 || rot == 270;
        final float fUpX = swap ? fyPix : fxPix, fUpY = swap ? fxPix : fyPix;
        final float[] cf = cropFraction(up[0], up[1], aspect);
        final float tanH = (cf[0] * up[0] * 0.5f) / fUpX;
        final float tanV = (cf[1] * up[1] * 0.5f) / fUpY;
        final float[] m = new float[16];
        m[0] = 1f / tanH;
        m[5] = 1f / tanV;
        m[10] = -(far + near) / (far - near);
        m[11] = -1f;
        m[14] = -2f * far * near / (far - near);
        return m;
    }

    /**
     * Distância focal em pixels para uma saída [outW]x[outH], a partir dos dados da câmera.
     * [calib] = LENS_INTRINSIC_CALIBRATION (fx, fy, cx, cy, s) no sistema da matriz ativa [activeW]x[activeH] (pode ser null).
     * Sem calibração usa a distância focal em mm e o tamanho físico do sensor. Devolve {fx, fy, cx, cy} na saída.
     */
    public static float[] intrinsicsFor(int outW, int outH, float[] calib, int activeW, int activeH,
                                        float focalMm, float sensorWmm, float sensorHmm) {
        // a saída é um recorte central (mesma proporção ou cortado) escalado da matriz ativa
        final float aOut = (float) outW / Math.max(1, outH), aAct = (float) activeW / Math.max(1, activeH);
        final float cropW = aOut < aAct ? activeH * aOut : activeW;          // largura usada da matriz ativa
        final float cropH = aOut < aAct ? activeH : activeW / aOut;
        final float scale = outW / Math.max(1f, cropW);
        if (calib != null && calib.length >= 4 && calib[0] > 1f && calib[1] > 1f) {
            final float offX = (activeW - cropW) * 0.5f, offY = (activeH - cropH) * 0.5f;
            return new float[] { calib[0] * scale, calib[1] * scale, (calib[2] - offX) * scale, (calib[3] - offY) * scale };
        }
        float fx;
        if (focalMm > 0f && sensorWmm > 0f) fx = focalMm / sensorWmm * activeW * scale;
        else fx = outW / (2f * (float) Math.tan(Math.toRadians(36.0)));        // palpite: ~72 graus de FOV horizontal
        return new float[] { fx, fx, outW * 0.5f, outH * 0.5f };
    }

    /** Escolhe, numa lista de tamanhos {w0,h0,w1,h1,...}, o de proporção [wantAspect] (tolerância 2%) mais perto da área [wantArea]. */
    public static int[] pickSize(int[] sizes, float wantAspect, long wantArea) {
        int bw = -1, bh = -1; long best = Long.MAX_VALUE;
        for (int pass = 0; pass < 2 && bw < 0; ++pass) {
            for (int i = 0; i + 1 < sizes.length; i += 2) {
                final int w = sizes[i], h = sizes[i + 1];
                if (w <= 0 || h <= 0) continue;
                if (pass == 0 && Math.abs((float) w / h - wantAspect) > 0.02f * wantAspect) continue;
                final long d = Math.abs((long) w * h - wantArea);
                if (d < best) { best = d; bw = w; bh = h; }
            }
        }
        return bw < 0 ? null : new int[] { bw, bh };
    }
}
