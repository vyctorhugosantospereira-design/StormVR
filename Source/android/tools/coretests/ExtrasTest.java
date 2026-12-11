import com.stormvr.app.core.AutoQuality;
import com.stormvr.app.core.TapDetector;
import com.stormvr.app.core.ThermalWatch;
import java.util.Random;

public final class ExtrasTest {
    public static void run() {
        T.section("AutoQuality");
        AutoQuality q = new AutoQuality(); q.reset(0);
        T.ok(q.next(10_000, 40000, 80000) == 40000, "sessao curta: nao muda");
        q.reset(0); q.onStatus(60_000, true); q.onStatus(66_000, false);
        T.ok(q.next(120_000, 40000, 80000) == 20000, "6 s ruins: desce 40 -> 20 Mbps");
        q.reset(0); for (int i = 0; i < 10; ++i) { q.onStatus(i * 30_000 + 1000, true); q.onStatus(i * 30_000 + 1300, false); }
        T.ok(q.next(300_000, 40000, 80000) == 40000, "soluços curtos (3 s em 5 min): mantem");
        q.reset(0);
        T.ok(q.next(11 * 60_000, 20000, 80000) == 40000, "10 min limpos: sobe 20 -> 40");
        q.reset(0);
        T.ok(q.next(11 * 60_000, 40000, 40000) == 40000, "nao passa do maximo escolhido");
        q.reset(0); q.onStatus(1000, true);
        T.ok(q.next(30_000, 5000, 80000) == 5000, "ja no minimo: fica");
        T.ok(AutoQuality.indexOf(30000) == 2, "30 Mbps cai no degrau de 20");

        T.section("TapDetector");
        Random r = new Random(3);
        // duas batidas: picos de 20 ms de 25 m/s², separados por 250 ms, com ruido de fundo de 0,5
        TapDetector d = new TapDetector(); int fired = 0;
        for (int t = 0; t < 2000; t += 5) {
            float m = (float) Math.abs(r.nextGaussian() * 0.5);
            if ((t >= 1000 && t < 1020) || (t >= 1250 && t < 1270)) m = 25;
            if (d.add(t, m)) fired++;
        }
        T.ok(fired == 1, "duas batidas = 1 atalho (" + fired + ")");
        // batida REAL tem "rabo" (o headset vibra ~60 ms depois do pico): 30 m/s² caindo, com ruido de fundo 1,0
        d = new TapDetector(); fired = 0;
        for (int t = 0; t < 3000; t += 5) {
            float m = (float) Math.abs(r.nextGaussian() * 1.0);
            for (int t0 : new int[]{1000, 1300}) if (t >= t0 && t < t0 + 80) { int k = t - t0; m = k < 15 ? 30 : (float) (7 * Math.exp(-(k - 15) / 25.0) + Math.abs(r.nextGaussian())); }
            if (d.add(t, m)) fired++;
        }
        T.ok(fired == 1, "batidas com vibracao depois do pico ainda contam (" + fired + ")");
        // uma batida so
        d = new TapDetector(); fired = 0;
        for (int t = 0; t < 2000; t += 5) { float m = (t >= 1000 && t < 1020) ? 25 : 0.3f; if (d.add(t, m)) fired++; }
        T.ok(fired == 0, "uma batida nao dispara");
        // batidas longe demais (800 ms)
        d = new TapDetector(); fired = 0;
        for (int t = 0; t < 3000; t += 5) { float m = ((t >= 1000 && t < 1020) || (t >= 1800 && t < 1820)) ? 25 : 0.3f; if (d.add(t, m)) fired++; }
        T.ok(fired == 0, "batidas com 800 ms de intervalo nao disparam");
        // andar / pular: ondas largas de 12 m/s² durando 150 ms a cada 400 ms
        d = new TapDetector(); fired = 0;
        for (int t = 0; t < 10000; t += 5) { float m = (t % 400) < 150 ? 12 : 2.5f; if (d.add(t, m)) fired++; }
        T.ok(fired == 0, "andar/pular (picos largos) nunca dispara");
        // virar a cabeca rapido com tremor: ruido forte continuo
        d = new TapDetector(); fired = 0;
        for (int t = 0; t < 10000; t += 5) { float m = (float) Math.abs(r.nextGaussian() * 6); if (d.add(t, m)) fired++; }
        T.ok(fired == 0, "movimento forte e bagunçado nao dispara (" + fired + ")");
        // quatro batidas seguidas = 1 atalho so (nao liga e desliga na hora)
        d = new TapDetector(); fired = 0;
        for (int t = 0; t < 3000; t += 5) { float m = (t >= 1000 && t < 1800 && (t - 1000) % 200 < 20) ? 25 : 0.3f; if (d.add(t, m)) fired++; }
        T.ok(fired == 1, "rajada de batidas = 1 atalho (" + fired + ")");

        T.section("ThermalWatch");
        ThermalWatch w = new ThermalWatch();
        T.ok(w.update(35, 0) == ThermalWatch.Level.OK, "35 C ok");
        T.ok(w.update(41.5f, 0) == ThermalWatch.Level.WARM, "41,5 C esquentando");
        T.ok(w.update(40.5f, 0) == ThermalWatch.Level.WARM, "40,5 C continua (histerese)");
        T.ok(w.update(38.5f, 0) == ThermalWatch.Level.OK, "38,5 C volta ao normal");
        T.ok(w.update(36, 3) == ThermalWatch.Level.HOT, "sistema diz severo = quente mesmo com bateria fria");
        T.ok(w.batteryMessage(14, false) != null && w.batteryMessage(13, false) == null, "aviso de 15% so uma vez");
        T.ok(w.batteryMessage(5, false) != null, "aviso de 5%");
        T.ok(w.batteryMessage(4, true) == null && w.batteryMessage(14, false) != null, "carregou: avisa de novo depois");
    }
}
