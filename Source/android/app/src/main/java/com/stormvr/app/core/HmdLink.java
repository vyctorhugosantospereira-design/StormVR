package com.stormvr.app.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * O que o driver conta ao celular (KbtHmdInfo, pc_driver/common/protocol.h) + o modelo de ATRASO usado pela reprojeção.
 * Java puro (testado no PC).
 */
public final class HmdLink {
    private HmdLink() {}

    public static final int INFO_MAGIC = 0x31495453;   // "STI1"
    public static final int INFO_PORT = 5559;
    public static final int INFO_SIZE = 64;
    public static final int F_PHONELENS = 1, F_RESTART = 2, F_RAWPOSE = 4;
    /** Flags do KbtHeadPacket (celular -> driver). */
    public static final int HEAD_F_TIMEWARP = 1 << 2, HEAD_F_PHONELENS = 1 << 3;

    /** Conteúdo de um KbtHmdInfo. */
    public static final class Info {
        public int flags;
        public float fovH, fovV, ipd, k1, k2, sep, hz;
        public int winW, winH;
        public long echoTimeUs;
        public int echoAgeUs;
        public boolean phoneLens() { return (flags & F_PHONELENS) != 0; }
        public boolean needsRestart() { return (flags & F_RESTART) != 0; }
        public boolean rawPose() { return (flags & F_RAWPOSE) != 0; }
        public float tanH() { return (float) Math.tan(Math.toRadians(fovH * 0.5)); }
        public float tanV() { return (float) Math.tan(Math.toRadians(fovV * 0.5)); }
        /** largura/altura de UM olho na janela do compositor */
        public float eyeAspect() { return winH > 0 ? (winW * 0.5f) / winH : 1f; }
    }

    /** Lê um pacote; null se não for um KbtHmdInfo válido. */
    public static Info parse(byte[] b, int len) {
        if (b == null || len != INFO_SIZE) return null;
        final ByteBuffer bb = ByteBuffer.wrap(b, 0, len).order(ByteOrder.LITTLE_ENDIAN);
        if (bb.getInt() != INFO_MAGIC) return null;
        final Info i = new Info();
        i.flags = bb.getInt();
        i.fovH = bb.getFloat(); i.fovV = bb.getFloat(); i.ipd = bb.getFloat();
        i.k1 = bb.getFloat(); i.k2 = bb.getFloat(); i.sep = bb.getFloat();
        i.winW = bb.getInt(); i.winH = bb.getInt(); i.hz = bb.getFloat();
        i.echoTimeUs = bb.getLong(); i.echoAgeUs = bb.getInt();
        if (!(i.fovH > 10f && i.fovH < 179f && i.fovV > 10f && i.fovV < 179f) || i.winW <= 0 || i.winH <= 0) return null;
        return i;
    }

    /** Monta um KbtHmdInfo (só para testes / simulador). */
    public static byte[] build(Info i) {
        final ByteBuffer bb = ByteBuffer.allocate(INFO_SIZE).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(INFO_MAGIC).putInt(i.flags).putFloat(i.fovH).putFloat(i.fovV).putFloat(i.ipd)
          .putFloat(i.k1).putFloat(i.k2).putFloat(i.sep).putInt(i.winW).putInt(i.winH).putFloat(i.hz)
          .putLong(i.echoTimeUs).putInt(i.echoAgeUs).putInt(0).putInt(0);
        return bb.array();
    }

    /**
     * Atraso entre a pose que o celular mandou e o quadro que chegou com ela.
     * atraso = ping (ida e volta, medido pelo eco do driver) + tempo do PC/codificação/decodificação (ajustável, padrão 30 ms).
     * O ping é filtrado (mediana das últimas 9 medidas): um pacote atrasado no Wi-Fi não faz a imagem "pular".
     */
    public static final class Latency {
        private final long[] pings = new long[9];
        private int n = 0, head = 0;
        private long rttNs = 20_000_000L;              // palpite até medir: 20 ms
        /** Tempo do PC + vídeo (render, codificação, decodificação), em ms. Ajuste fino na tela de configurações. */
        public volatile float pipelineMs = 30f;

        /** Nova medida de ida e volta a partir de um KbtHmdInfo. [nowUs] no mesmo relógio do timeUs do celular. */
        public synchronized void onEcho(long nowUs, long echoTimeUs, int echoAgeUs) {
            if (echoTimeUs <= 0) return;
            final long rtt = (nowUs - echoTimeUs - Math.max(0, echoAgeUs)) * 1000L;
            if (rtt < 0 || rtt > 1_000_000_000L) return;          // relógio estranho / pacote muito velho
            pings[head] = rtt; head = (head + 1) % pings.length; if (n < pings.length) n++;
            final long[] c = java.util.Arrays.copyOf(n == pings.length ? pings : java.util.Arrays.copyOf(pings, n), n);
            java.util.Arrays.sort(c);
            rttNs = c[n / 2];
        }
        public synchronized long rttNs() { return rttNs; }
        /** Atraso total (ns) entre a pose enviada e a chegada do quadro desenhado com ela. */
        public synchronized long totalNs() { return rttNs + (long) (pipelineMs * 1_000_000L); }
        /** Instante (relógio dos sensores) da orientação com que foi desenhado um quadro que chegou em [arrivalNs]. */
        public long imageTimeNs(long arrivalNs) { return arrivalNs - totalNs(); }
    }
}
