import com.stormvr.app.core.PcDiscovery;
import java.net.InetAddress;
import java.nio.*;
import java.util.*;

public final class DiscoveryTest {
    public static void run() throws Exception {
        T.section("PcDiscovery (formato)");
        byte[] q = PcDiscovery.query(77);
        T.ok(q.length == 8 && ByteBuffer.wrap(q).order(ByteOrder.LITTLE_ENDIAN).getInt() == 0x31445453, "pedido STD1 de 8 bytes");
        ByteBuffer r = ByteBuffer.allocate(80).order(ByteOrder.LITTLE_ENDIAN);
        r.putInt(0x31525453).putInt(77).putShort((short) 5556).putShort((short) 5557).putShort((short) 1).putShort((short) 1);
        r.put("PC-do-Hygor".getBytes("UTF-8"));
        PcDiscovery.Found f = PcDiscovery.parseReply(r.array(), 80, 77, "192.168.0.5");
        T.ok(f != null && f.name.equals("PC-do-Hygor") && f.headPort == 5556 && f.hmd && f.ip.equals("192.168.0.5"), "resposta lida: " + f);
        T.ok(PcDiscovery.parseReply(r.array(), 80, 78, "x") == null, "resposta de outra busca ignorada");
        T.ok(!PcDiscovery.broadcastAddresses().isEmpty(), "tem endereco de broadcast");
    }

    /** Busca de verdade contra o driver rodando (test_host com STORM_TEST_HOLD). */
    public static int live() throws Exception {
        long end = System.currentTimeMillis() + 60_000;
        while (System.currentTimeMillis() < end) {
            List<PcDiscovery.Found> l = PcDiscovery.search(Collections.singletonList(InetAddress.getByName("127.0.0.1")), 800);
            if (!l.isEmpty()) { System.out.println("descoberta AO VIVO: o app achou o driver -> " + l.get(0) + " portas " + l.get(0).headPort + "/" + l.get(0).handPort); return 0; }
        }
        System.out.println("FALHOU: o app nao achou o driver em 60 s");
        return 1;
    }
}
