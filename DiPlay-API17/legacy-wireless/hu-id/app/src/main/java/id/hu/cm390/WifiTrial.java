package id.hu.cm390;

import android.content.Context;
import android.net.wifi.p2p.WifiP2pManager;
import android.os.Handler;
import android.os.Looper;

final class WifiTrial {
    private final Main screen;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WifiP2pManager manager;
    private WifiP2pManager.Channel channel;
    private boolean created, closed, ready;

    WifiTrial(Main screen) {
        this.screen = screen;
    }

    void start() {
        try {
            manager = (WifiP2pManager) screen.getSystemService(Context.WIFI_P2P_SERVICE);
            if (manager == null) {
                screen.show("Wi-Fi Direct tidak tersedia.");
                return;
            }
            channel = manager.initialize(screen, Looper.getMainLooper(),
                    () -> screen.show("Kanal Wi-Fi Direct terputus."));
            if (channel == null) {
                screen.show("Gagal membuka kanal Wi-Fi Direct.");
                return;
            }
            screen.show("Wi-Fi Direct • membuat grup sementara");
            manager.createGroup(channel, new WifiP2pManager.ActionListener() {
                public void onSuccess() {
                    created = true;
                    if (closed) remove();
                    else inspect(0);
                }
                public void onFailure(int reason) {
                    if (!closed) screen.show("Grup gagal dibuat • " + explain(reason));
                }
            });
        } catch (RuntimeException error) {
            screen.show("Wi-Fi Direct gagal • " + error);
        }
    }

    private String explain(int reason) {
        if (reason == WifiP2pManager.BUSY) return "layanan sibuk (2)";
        if (reason == WifiP2pManager.P2P_UNSUPPORTED) return "fitur tidak didukung (1)";
        return "kesalahan sistem (" + reason + ")";
    }

    private void inspect(int attempt) {
        if (closed || ready) return;
        try {
            manager.requestGroupInfo(channel, group -> {
                if (closed || ready || group == null || !group.isGroupOwner()) return;
                ready = true;
                screen.show("Wi-Fi Direct • HU menjadi pemilik grup • " + group.getInterface());
            });
            handler.postDelayed(() -> {
                if (closed || ready) return;
                if (attempt < 14) inspect(attempt + 1);
                else screen.show("Wi-Fi Direct • status pemilik grup belum terkonfirmasi setelah 15 detik.");
            }, 1000);
        } catch (RuntimeException error) {
            screen.show("Pemeriksaan grup gagal • " + error);
        }
    }

    void close() {
        if (closed) return;
        closed = true;
        handler.removeCallbacksAndMessages(null);
        if (created) remove();
    }

    private void remove() {
        try {
            manager.removeGroup(channel, new WifiP2pManager.ActionListener() {
                public void onSuccess() { screen.show("Grup uji Wi-Fi Direct dilepas."); }
                public void onFailure(int reason) { screen.show("Gagal melepas grup • " + explain(reason)); }
            });
        } catch (RuntimeException error) {
            screen.show("Gagal melepas grup • " + error);
        }
    }
}
