package com.stormvr.app.core;

/**
 * QUALIDADE AUTOMÁTICA do vídeo (Moonlight): o Moonlight avisa quando a conexão fica "ruim" (perda de pacotes / atraso).
 * Não dá para trocar a taxa de bits no meio do jogo (o Sunshine fixa ao conectar), então este controle decide a taxa da
 * PRÓXIMA conexão: Wi-Fi ruim por muito tempo = desce um degrau; sessão longa e limpa = sobe um degrau (até o máximo
 * escolhido pelo usuário). Java puro (testado no PC).
 */
public final class AutoQuality {
    /** Degraus de taxa (kbps). */
    public static final int[] STEPS = { 5000, 10000, 20000, 40000, 80000 };
    /** Ruim por 5 s seguidos-ou-somados, ou mais de 8% do tempo = desce. */
    public static final long POOR_MS = 5000;
    public static final double POOR_FRACTION = 0.08;
    /** Limpo por 10 min = sobe. */
    public static final long CLEAN_MS = 10 * 60 * 1000;

    private long poorMs = 0, okMs = 0, lastT = -1;
    private boolean poor = false;

    /** O Moonlight mudou o estado da conexão (connectionStatusUpdate: 0 = boa, 1 = ruim). */
    public synchronized void onStatus(long nowMs, boolean isPoor) { tick(nowMs); poor = isPoor; }

    /** Conta o tempo até agora no estado atual. */
    public synchronized void tick(long nowMs) {
        if (lastT >= 0 && nowMs > lastT) { if (poor) poorMs += nowMs - lastT; else okMs += nowMs - lastT; }
        lastT = nowMs;
    }

    public synchronized long poorMs() { return poorMs; }
    public synchronized long okMs() { return okMs; }

    /** Começa uma sessão nova (zera a contagem). */
    public synchronized void reset(long nowMs) { poorMs = 0; okMs = 0; poor = false; lastT = nowMs; }

    /** Taxa para a próxima conexão, dado o que aconteceu nesta. [maxKbps] = teto escolhido pelo usuário. */
    public synchronized int next(long nowMs, int currentKbps, int maxKbps) {
        tick(nowMs);
        final int i = indexOf(currentKbps), max = indexOf(maxKbps);
        final long total = poorMs + okMs;
        if (total < 20_000) return currentKbps;                                   // sessão curta demais para julgar
        if (poorMs >= POOR_MS || (total > 0 && poorMs > POOR_FRACTION * total)) return STEPS[Math.max(0, i - 1)];
        if (poorMs == 0 && okMs >= CLEAN_MS && i < max) return STEPS[i + 1];
        return STEPS[Math.min(i, max)];
    }

    /** Degrau mais próximo (para baixo) de uma taxa qualquer. */
    public static int indexOf(int kbps) {
        int best = 0;
        for (int i = 0; i < STEPS.length; ++i) if (STEPS[i] <= kbps) best = i;
        return best;
    }
}
