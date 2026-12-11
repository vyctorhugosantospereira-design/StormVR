import com.stormvr.app.core.HmdLink;
import java.nio.file.*;

public final class HmdLinkTest {
    public static void run(String cppBin) throws Exception {
        T.section("HmdLink");
        if (cppBin != null) {
            byte[] b = Files.readAllBytes(Paths.get(cppBin));
            T.ok(b.length == 64, "struct do C++ tem 64 bytes");
            HmdLink.Info i = HmdLink.parse(b, b.length);
            T.ok(i != null, "Java le o KbtHmdInfo do driver");
            if (i != null) {
                T.near(i.fovH, 96.5, 1e-6, "fovH"); T.near(i.fovV, 101.25, 1e-6, "fovV"); T.near(i.ipd, 0.064, 1e-7, "ipd");
                T.near(i.k1, 0.31, 1e-7, "k1"); T.near(i.k2, 0.52, 1e-7, "k2"); T.near(i.sep, -0.015, 1e-7, "sep");
                T.ok(i.winW == 2400 && i.winH == 1080, "janela"); T.near(i.hz, 90, 0, "hz");
                T.ok(i.echoTimeUs == 123456789012L && i.echoAgeUs == 4321, "eco do relogio");
                T.ok(i.phoneLens() && i.rawPose() && !i.needsRestart(), "flags");
                T.near(i.eyeAspect(), 1200.0 / 1080, 1e-6, "proporcao do olho");
            }
        }
        T.ok(HmdLink.parse(new byte[64], 64) == null, "lixo recusado");
        T.ok(HmdLink.parse(new byte[60], 60) == null, "tamanho errado recusado");
        HmdLink.Latency l = new HmdLink.Latency();
        l.pipelineMs = 30;
        long now = 10_000_000;
        // pings de 18-22 ms com um pacote atrasado de 300 ms no meio: a mediana ignora
        int[] ms = {20, 18, 22, 300, 21, 19, 20};
        for (int m : ms) l.onEcho(now + m * 1000L + 500, now, 500);
        T.near(l.rttNs() / 1e6, 20, 0.01, "ping = mediana (pacote atrasado ignorado)");
        T.near(l.totalNs() / 1e6, 50, 0.01, "atraso total = ping + pipeline");
        T.ok(l.imageTimeNs(1_000_000_000L) == 1_000_000_000L - 50_000_000L, "instante da pose do quadro");
        l.onEcho(now, now + 5000, 0);   // relogio voltou: ignora
        T.near(l.rttNs() / 1e6, 20, 0.01, "medida negativa ignorada");
    }
}
