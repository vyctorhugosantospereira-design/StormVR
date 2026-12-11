package com.stormvr.app.core;

/**
 * Aviso de TEMPERATURA e BATERIA dentro do VR (celular na cabeça esquenta e o Android reduz o desempenho sozinho).
 * Decide quando avisar, com folga para não ficar repetindo. Java puro (testado no PC).
 */
public final class ThermalWatch {
    public enum Level { OK, WARM, HOT }
    /** Status térmico do Android (PowerManager.THERMAL_STATUS_*): 0 nenhum, 1 leve, 2 moderado, 3 severo, 4 crítico... */
    public static final int MODERATE = 2, SEVERE = 3;

    private Level level = Level.OK;
    private boolean lowWarned = false, criticalWarned = false;

    /** Nível pela temperatura da bateria (°C) e pelo status térmico do sistema (-1 = desconhecido). Histerese de 2 °C. */
    public Level update(float batteryC, int thermalStatus) {
        Level next;
        if (thermalStatus >= SEVERE || batteryC >= 45f) next = Level.HOT;
        else if (thermalStatus == MODERATE || batteryC >= 41f) next = Level.WARM;
        else next = Level.OK;
        // só desce de nível com 2 °C de folga (sem pisca-pisca perto do limite)
        if (next.ordinal() < level.ordinal()) {
            final float limit = level == Level.HOT ? 45f : 41f;
            final int stLimit = level == Level.HOT ? SEVERE : MODERATE;
            if (batteryC > limit - 2f || thermalStatus >= stLimit) next = level;
        }
        level = next;
        return level;
    }

    public Level level() { return level; }

    /** Mensagem de bateria (só uma vez em 15% e uma vez em 5%), ou null. */
    public String batteryMessage(int percent, boolean charging) {
        if (charging) { lowWarned = false; criticalWarned = false; return null; }
        if (percent <= 5 && !criticalWarned) { criticalWarned = true; lowWarned = true; return "Bateria em " + percent + "%: o celular vai desligar logo"; }
        if (percent <= 15 && !lowWarned) { lowWarned = true; return "Bateria em " + percent + "%"; }
        if (percent > 20) { lowWarned = false; criticalWarned = false; }
        return null;
    }

    public static String describe(Level l, float batteryC) {
        switch (l) {
            case HOT: return String.format(java.util.Locale.ROOT, "Celular MUITO quente (%.0f °C): pause um pouco ou ative o modo leve", batteryC);
            case WARM: return String.format(java.util.Locale.ROOT, "Celular esquentando (%.0f °C): o desempenho pode cair", batteryC);
            default: return "";
        }
    }
}
