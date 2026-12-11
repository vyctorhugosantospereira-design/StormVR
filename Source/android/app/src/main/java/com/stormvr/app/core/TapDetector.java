package com.stormvr.app.core;

/**
 * DUAS BATIDINHAS no headset (dedo na lateral) = atalho, sem tocar na tela. Usado para "espiar o quarto" (liga/desliga a câmera).
 * Lê a aceleração linear (sem a gravidade) e procura dois picos curtos e fortes separados por 120-500 ms, com a cabeça
 * calma antes e entre eles. Andar, virar a cabeça ou pular não disparam: movimento de cabeça é largo (dura muito) ou
 * bagunçado (muita agitação em volta), e a batida é um pico de poucos milissegundos num fundo calmo.
 * Java puro (testado no PC).
 */
public final class TapDetector {
    public float threshold = 9f;          // m/s² do pico (batida de dedo dá 15-40; andar dá 2-5)
    public long minGapMs = 120, maxGapMs = 500;
    public long maxPeakMs = 60;           // o pico tem que acabar rápido
    public long quietMs = 250;            // janela antes da 1ª batida que tem que estar calma
    public float quietLevel = 3f;         // acima disso conta como "agitado"
    public double maxBusy = 0.12;         // fração máxima de amostras agitadas na janela calma

    private static final int N = 256;
    private final long[] ts = new long[N];
    private final boolean[] loud = new boolean[N];
    private int head = 0, count = 0;

    private long peakStart = -1, firstTap = -1, firstTapEnd = -1, lastFire = -10_000;
    private boolean inPeak = false;

    /** Fração de amostras agitadas no intervalo [a, b] (ms). */
    private double busy(long a, long b) {
        int n = 0, l = 0;
        for (int k = 0; k < count; ++k) {
            final int i = (head - 1 - k + N) % N;
            if (ts[i] < a) break;
            if (ts[i] > b) continue;
            n++; if (loud[i]) l++;
        }
        return n == 0 ? 0 : (double) l / n;
    }

    /** Nova amostra (ms, |aceleração linear|). Devolve true quando reconhece a 2ª batida. */
    public boolean add(long tMs, float mag) {
        boolean fired = false;
        if (mag >= threshold) {
            if (!inPeak) { inPeak = true; peakStart = tMs; }
        } else if (inPeak) {
            inPeak = false;
            final long dur = tMs - peakStart;
            if (dur > maxPeakMs) {
                firstTap = -1;                                       // movimento longo = não é batida
            } else if (firstTap >= 0) {
                final long gap = peakStart - firstTap;
                final boolean calmBetween = busy(firstTapEnd + 60, peakStart - 10) <= 2 * maxBusy;
                if (gap >= minGapMs && gap <= maxGapMs && calmBetween && tMs - lastFire > 800) {
                    fired = true; firstTap = -1; lastFire = tMs;
                } else {
                    firstTap = -1;
                    if (busy(peakStart - quietMs, peakStart - 10) <= maxBusy) { firstTap = peakStart; firstTapEnd = tMs; }
                }
            } else if (busy(peakStart - quietMs, peakStart - 10) <= maxBusy && count > 10) {
                firstTap = peakStart; firstTapEnd = tMs;
            }
        }
        if (firstTap >= 0 && !inPeak && tMs - firstTap > maxGapMs) firstTap = -1;
        ts[head] = tMs; loud[head] = mag >= quietLevel; head = (head + 1) % N; if (count < N) count++;
        return fired;
    }
}
