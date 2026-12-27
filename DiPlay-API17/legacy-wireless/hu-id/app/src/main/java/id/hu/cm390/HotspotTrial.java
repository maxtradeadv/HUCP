package id.hu.cm390;

import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

final class HotspotTrial implements AutoCloseable {
    private static final int PORT = 8765;
    private final Main screen;
    private final List<ServerSocket> listeners = new ArrayList<>();
    private volatile boolean closed;

    HotspotTrial(Main screen) {
        this.screen = screen;
    }

    void start() {
        new Thread(this::listen, "DiPlayHotspot").start();
    }

    private void listen() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            if (interfaces != null) {
                while (!closed && interfaces.hasMoreElements()) {
                    NetworkInterface network = interfaces.nextElement();
                    if (!network.isUp() || !network.getName().matches("(wlan|swlan|softap|ap|tiwlan|br|eth)[0-9]*")) {
                        continue;
                    }
                    Enumeration<InetAddress> addresses = network.getInetAddresses();
                    while (!closed && addresses.hasMoreElements()) {
                        InetAddress address = addresses.nextElement();
                        if (address instanceof Inet4Address && address.isSiteLocalAddress()) bind(address);
                    }
                }
            }
            synchronized (this) {
                if (!closed && listeners.isEmpty()) {
                    screen.show("Hotspot • alamat lokal HU belum ditemukan. Aktifkan hotspot lalu ulangi tes.");
                }
            }
        } catch (IOException | RuntimeException error) {
            if (!closed) screen.show("Hotspot • pemeriksaan gagal • " + error.getMessage());
        }
    }

    private synchronized void bind(InetAddress address) {
        if (closed) return;
        ServerSocket listener = null;
        try {
            listener = new ServerSocket();
            listener.bind(new InetSocketAddress(address, PORT));
            listeners.add(listener);
            screen.show("Hotspot • buka di Safari http://" + address.getHostAddress() + ":" + PORT + "/uji");
            ServerSocket active = listener;
            new Thread(() -> accept(active), "DiPlayHotspotHttp").start();
        } catch (IOException error) {
            if (listener != null) try { listener.close(); } catch (IOException ignored) { }
            screen.show("Hotspot • gagal membuka alamat " + address.getHostAddress() + ":" + PORT);
        }
    }

    private void accept(ServerSocket listener) {
        while (!closed) {
            try (Socket client = listener.accept()) {
                client.setSoTimeout(1500);
                if (!closed && client.getInetAddress().isSiteLocalAddress()) respond(client);
            } catch (IOException error) {
                if (closed || listener.isClosed()) return;
            }
        }
    }

    private void respond(Socket client) throws IOException {
        InputStream input = client.getInputStream();
        byte[] line = new byte[128];
        int count = 0;
        while (count < line.length) {
            int next = input.read();
            if (next == -1) return;
            if (next == '\n') break;
            line[count++] = (byte) next;
        }
        if (count == line.length) return;
        int headerBytes = 0;
        int lineBytes = 0;
        while (headerBytes++ < 8192) {
            int next = input.read();
            if (next == -1) return;
            if (next == '\n') {
                if (lineBytes == 0) break;
                lineBytes = 0;
            } else if (next != '\r') lineBytes++;
        }
        if (headerBytes > 8192) return;
        boolean ok = new String(line, 0, count, StandardCharsets.US_ASCII).startsWith("GET /uji HTTP/");
        byte[] body = (ok ? "iPhone berhasil menjangkau HU lewat jaringan lokal.\n" : "Buka /uji\n")
                .getBytes(StandardCharsets.UTF_8);
        String status = ok ? "200 OK" : "404 Not Found";
        client.getOutputStream().write(("HTTP/1.0 " + status + "\r\nContent-Type: text/plain; charset=utf-8"
                + "\r\nConnection: close\r\nContent-Length: " + body.length + "\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII));
        client.getOutputStream().write(body);
        if (ok && !closed) screen.show("Hotspot • permintaan /uji diterima. Jaringan lokal terjangkau.");
    }

    @Override public synchronized void close() {
        closed = true;
        for (ServerSocket listener : listeners) {
            try { listener.close(); } catch (IOException ignored) { }
        }
        listeners.clear();
    }
}
