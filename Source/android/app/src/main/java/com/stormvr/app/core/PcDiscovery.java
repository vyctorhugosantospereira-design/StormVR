package com.stormvr.app.core;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * ACHAR O PC SOZINHO: manda "quem é o PC do StormVR?" (KbtDiscoverQuery, "STD1") em broadcast na rede e espera as respostas
 * do driver (KbtDiscoverReply, "STR1"). Sem digitar IP. Precisa do driver StormVR instalado e o SteamVR aberto no PC.
 * Java puro (só java.net): roda no celular e nos testes do PC (contra o driver de verdade).
 * NÃO chamar na thread principal do Android (bloqueia até [timeoutMs]).
 */
public final class PcDiscovery {
    private PcDiscovery() {}

    public static final int PORT = 5562;
    public static final int QUERY_MAGIC = 0x31445453;   // "STD1"
    public static final int REPLY_MAGIC = 0x31525453;   // "STR1"
    public static final int REPLY_SIZE = 80;

    /** Um PC que respondeu. */
    public static final class Found {
        public String ip = "", name = "";
        public int headPort, handPort;
        public boolean hmd;
        @Override public String toString() { return name + " (" + ip + ")"; }
    }

    public static byte[] query(int nonce) {
        return ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(QUERY_MAGIC).putInt(nonce).array();
    }

    /** Lê uma resposta; null se não for do StormVR ou não for desta busca ([nonce]). */
    public static Found parseReply(byte[] b, int len, int nonce, String ip) {
        if (b == null || len != REPLY_SIZE) return null;
        final ByteBuffer bb = ByteBuffer.wrap(b, 0, len).order(ByteOrder.LITTLE_ENDIAN);
        if (bb.getInt() != REPLY_MAGIC || bb.getInt() != nonce) return null;
        final Found f = new Found();
        f.ip = ip;
        f.headPort = bb.getShort() & 0xffff;
        f.handPort = bb.getShort() & 0xffff;
        bb.getShort();                                   // versão
        f.hmd = (bb.getShort() & 1) != 0;
        final byte[] name = new byte[64];
        bb.get(name);
        int n = 0; while (n < name.length && name[n] != 0) n++;
        f.name = new String(name, 0, n, StandardCharsets.UTF_8);
        if (f.name.isEmpty()) f.name = "PC";
        return f;
    }

    /** Endereços de broadcast de todas as redes ligadas (Wi-Fi, ponto de acesso...) + 255.255.255.255. */
    public static List<InetAddress> broadcastAddresses() {
        final List<InetAddress> out = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    final InetAddress bc = ia.getBroadcast();
                    if (bc instanceof Inet4Address && !out.contains(bc)) out.add(bc);
                }
            }
        } catch (Exception ignored) { }
        try { out.add(InetAddress.getByName("255.255.255.255")); } catch (Exception ignored) { }
        return out;
    }

    /** Procura por [timeoutMs] (repete o pedido 3x: o Wi-Fi perde broadcast às vezes). Devolve os PCs achados, sem repetir. */
    public static List<Found> search(List<InetAddress> targets, int timeoutMs) throws java.io.IOException {
        final int nonce = new Random().nextInt() | 1;
        final byte[] q = query(nonce);
        final Map<String, Found> found = new LinkedHashMap<>();
        try (DatagramSocket s = new DatagramSocket()) {
            s.setBroadcast(true);
            final long end = System.currentTimeMillis() + timeoutMs;
            final byte[] buf = new byte[256];
            int sends = 0;
            long nextSend = 0;
            while (true) {
                final long now = System.currentTimeMillis();
                if (now >= end) break;
                if (sends < 3 && now >= nextSend) {
                    for (InetAddress t : targets) {
                        try { s.send(new DatagramPacket(q, q.length, t, PORT)); } catch (Exception ignored) { }
                    }
                    sends++;
                    nextSend = now + Math.max(100, timeoutMs / 4);
                }
                final long wake = sends < 3 ? Math.min(end, nextSend) : end;
                s.setSoTimeout((int) Math.max(1, wake - now));
                final DatagramPacket p = new DatagramPacket(buf, buf.length);
                try { s.receive(p); } catch (SocketTimeoutException e) { continue; }
                final String ip = p.getAddress().getHostAddress();
                final Found f = parseReply(p.getData(), p.getLength(), nonce, ip);
                if (f != null && !found.containsKey(ip)) found.put(ip, f);
            }
        }
        return new ArrayList<>(found.values());
    }
}
