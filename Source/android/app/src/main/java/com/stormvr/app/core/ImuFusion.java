package com.stormvr.app.core;

/**
 * Orientação de um controle a partir do giroscópio + acelerômetro (filtro de Madgwick, 6 eixos) — a mesma ideia do
 * firmware do ESP32 (imu_fusion.h). Usado para os JOY-CON / Pro Controller: o Android entrega os sensores crus deles.
 * Quaternion (w,x,y,z) do corpo do controle em relação ao mundo (Z = cima). O yaw deriva devagar (sem bússola):
 * o "recentrar" corrige. Também tira o viés do giroscópio sozinho quando o controle fica parado.
 * Java puro (testado no PC).
 */
public final class ImuFusion {
    public float beta = 0.06f;                 // maior = o acelerômetro corrige mais rápido (e treme mais)
    public final float[] q = { 1, 0, 0, 0 };
    private final float[] bias = new float[3];
    private long lastNs = -1;
    private int stillCount = 0;
    private boolean init = false;

    /** Giroscópio (rad/s) + acelerômetro (m/s², qualquer escala) no instante [tNs]. */
    public void update(long tNs, float gx, float gy, float gz, float ax, float ay, float az) {
        final float an = (float) Math.sqrt(ax * ax + ay * ay + az * az);
        if (!init) {                                           // começa alinhado com a gravidade (sem esperar o filtro convergir)
            if (an < 1e-3f) return;
            initFromAccel(ax / an, ay / an, az / an);
            init = true; lastNs = tNs; return;
        }
        float dt = (tNs - lastNs) / 1e9f;
        lastNs = tNs;
        if (dt <= 0f || dt > 0.1f) return;
        // viés: parado (giro pequeno e aceleração ~1 g) por ~0,5 s => média lenta do giro vira o viés
        final float gm = (float) Math.sqrt(gx * gx + gy * gy + gz * gz);
        if (gm < 0.05f && Math.abs(an - 9.81f) < 0.5f) { if (++stillCount > 50) { bias[0] += 0.02f * (gx - bias[0]); bias[1] += 0.02f * (gy - bias[1]); bias[2] += 0.02f * (gz - bias[2]); } }
        else stillCount = 0;
        gx -= bias[0]; gy -= bias[1]; gz -= bias[2];

        float q0 = q[0], q1 = q[1], q2 = q[2], q3 = q[3];
        float qd0 = 0.5f * (-q1 * gx - q2 * gy - q3 * gz);
        float qd1 = 0.5f * (q0 * gx + q2 * gz - q3 * gy);
        float qd2 = 0.5f * (q0 * gy - q1 * gz + q3 * gx);
        float qd3 = 0.5f * (q0 * gz + q1 * gy - q2 * gx);
        if (an > 1e-3f && Math.abs(an - 9.81f) < 3f) {        // aceleração perto de 1 g: confia na direção da gravidade
            final float axn = ax / an, ayn = ay / an, azn = az / an;
            final float f1 = 2f * (q1 * q3 - q0 * q2) - axn;
            final float f2 = 2f * (q0 * q1 + q2 * q3) - ayn;
            final float f3 = 2f * (0.5f - q1 * q1 - q2 * q2) - azn;
            float s0 = -2f * q2 * f1 + 2f * q1 * f2;
            float s1 = 2f * q3 * f1 + 2f * q0 * f2 - 4f * q1 * f3;
            float s2 = -2f * q0 * f1 + 2f * q3 * f2 - 4f * q2 * f3;
            float s3 = 2f * q1 * f1 + 2f * q2 * f2;
            final float sn = (float) Math.sqrt(s0 * s0 + s1 * s1 + s2 * s2 + s3 * s3);
            if (sn > 1e-9f) { qd0 -= beta * s0 / sn; qd1 -= beta * s1 / sn; qd2 -= beta * s2 / sn; qd3 -= beta * s3 / sn; }
        }
        q0 += qd0 * dt; q1 += qd1 * dt; q2 += qd2 * dt; q3 += qd3 * dt;
        final float n = (float) Math.sqrt(q0 * q0 + q1 * q1 + q2 * q2 + q3 * q3);
        q[0] = q0 / n; q[1] = q1 / n; q[2] = q2 / n; q[3] = q3 / n;
    }

    /** Quaternion que leva o "cima" do corpo (gravidade medida) para o Z do mundo, sem yaw. */
    private void initFromAccel(float ax, float ay, float az) {
        // rotação mínima de (ax,ay,az) (cima no corpo) para (0,0,1)
        final float cx = ay, cy = -ax, cz = 0f;               // eixo = a x z
        final float d = az;
        final float w = 1f + d;
        if (w < 1e-6f) { q[0] = 0; q[1] = 1; q[2] = 0; q[3] = 0; return; }
        final float n = (float) Math.sqrt(w * w + cx * cx + cy * cy + cz * cz);
        // quaternion corpo->mundo = conjugado da rotação mundo->corpo
        q[0] = w / n; q[1] = cx / n; q[2] = cy / n; q[3] = cz / n;
    }

    public float[] bias() { return bias.clone(); }

    /** Graus [roll, pitch, yaw] (convenção Z-Y-X, igual ao ControllerUdp.quatToEuler). */
    public float[] euler() {
        final double d = 180.0 / Math.PI;
        final float w = q[0], x = q[1], y = q[2], z = q[3];
        final double roll = Math.atan2(2.0 * (w * x + y * z), 1.0 - 2.0 * (x * x + y * y)) * d;
        final double pitch = Math.asin(Math.max(-1.0, Math.min(1.0, 2.0 * (w * y - z * x)))) * d;
        final double yaw = Math.atan2(2.0 * (w * z + x * y), 1.0 - 2.0 * (y * y + z * z)) * d;
        return new float[] { (float) roll, (float) pitch, (float) yaw };
    }

    /** Botões do Joy-Con/Pro (códigos KeyEvent do Android) -> bits KBT_BTN_* do protocolo. 0 = botão sem uso. */
    public static int buttonBit(int keyCode) {
        switch (keyCode) {
            case 104: case 105: return 1 << 1;   // ZL / ZR (BUTTON_L2/R2) = gatilho
            case 102: case 103: return 1 << 0;   // L / R (BUTTON_L1/R1) = grip
            case 96: return 1 << 2;              // A
            case 97: return 1 << 3;              // B
            case 99: return 1 << 4;              // X
            case 100: return 1 << 5;             // Y
            case 108: case 109: return 1 << 6;   // + / - (START/SELECT) = menu
            case 106: case 107: return 1 << 7;   // clique do analógico
            default: return 0;
        }
    }
}
