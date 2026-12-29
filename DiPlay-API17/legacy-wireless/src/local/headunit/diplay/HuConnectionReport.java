package local.headunit.diplay;

import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Build;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Local export of structured connection metadata from the original wireless service. */
final class HuConnectionReport {
    private static final int MAX_EVENTS = 180;

    private HuConnectionReport() {}

    static String collect(Context context) throws Exception {
        StringBuilder report = new StringBuilder("HUPLAY • Diagnostik koneksi\n");
        report.append("HU ").append(Build.MODEL).append(" / ").append(Build.HARDWARE)
                .append(" • Android ").append(Build.VERSION.RELEASE)
                .append(" • API ").append(Build.VERSION.SDK_INT).append('\n');
        report.append("Wi-Fi Direct terdaftar • ").append(
                yes(context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)))
                .append("\nHotspot aktif • ").append(yes(HybridNetwork.isApEnabled(context))).append('\n');

        UsbManager usb = (UsbManager) context.getSystemService(Context.USB_SERVICE);
        int adapters = 0;
        if (usb != null) {
            for (UsbDevice device : usb.getDeviceList().values()) {
                if (!UsbBluetoothProbe.isCandidate(device)) continue;
                adapters++;
                report.append(String.format(Locale.US, "Adaptor USB %04X:%04X • izin %s\n",
                        device.getVendorId(), device.getProductId(), yes(usb.hasPermission(device))));
            }
        }
        if (adapters == 0) report.append("Adaptor USB Bluetooth belum terdeteksi.\n");

        List<DiagnosticLog.Entry> rows = DiagnosticLog.reportRows(context);
        SimpleDateFormat clock = new SimpleDateFormat("HH:mm:ss", Locale.US);
        StringBuilder recent = new StringBuilder();
        int included = 0;
        boolean missingKey = false;
        for (int i = rows.size() - 1; i >= 0 && included < MAX_EVENTS; i--) {
            DiagnosticLog.Entry row = rows.get(i);
            String line = summarize(row.type, row.detail());
            if (line == null) continue;
            if (line.contains("kunci pasangan tidak ditemukan")) missingKey = true;
            recent.insert(0, clock.format(new Date(row.time)) + "  " + line + "\n");
            included++;
        }
        if (missingKey) {
            report.append("\nJika percobaan berakhir di HCI 0x06, tekan Pasangkan ulang. Lupakan nama HU dari Bluetooth ")
                    .append("serta CarPlay di iPhone sebelum memasangkan ulang.\n");
        }
        report.append("\nTahap koneksi terakhir\n");
        return report.append(included == 0 ? "Belum ada percobaan koneksi.\n" : recent).toString();
    }

    static String summarize(String type, JSONObject detail) {
        if (detail == null) return null;
        if ("AUDIO_FOCUS".equals(type)) {
            String event = detail.optString("detail").split(" ", 2)[0];
            if (!event.matches("granted|denied|change=-?[0-9]+|playback_ended|foreground_retry_allowed")) return null;
            return "Fokus audio • " + safeToken(detail.optString("role")) + " • " + event
                    + " • volume " + detail.optInt("focusStreamVolume",-1);
        }
        if ("MEDIA".equals(type) || "AIRPLAY".equals(type)) {
            String[] fields = detail.optString("detail").split(" ");
            if (fields.length == 0) return null;
            String event = fields[0];
            if (event.startsWith("audio_failed=")) return "Audio gagal • " + safeToken(event.substring(13));
            if (!(event.equals("audio_profile") || event.equals("audio_setup") || event.equals("audio_started")
                    || event.equals("audio_stream_start") || event.equals("audio_first_pcm_written")
                    || event.equals("audio_music_starved") || event.equals("audio_stopped")
                    || event.equals("audio_stream_failed") || event.equals("audio_decrypt_failed")
                    || event.equals("audio_receive_failed"))) return null;
            StringBuilder message = new StringBuilder("Audio • ").append(event);
            for (String field : fields) {
                if (field.matches("(mode|aac|buffered|codec|type|role|kind|streamType|sampleRate|stage|success|error|result)=[A-Za-z0-9_]{1,45}"))
                    message.append(' ').append(field);
            }
            return message.toString();
        }
        if ("HYBRID_START_SESSION_SENT".equals(type))
            return "AirPlay • " + ("retry".equals(detail.optString("stage")) ? "undangan ulang" : "undangan awal")
                + " • port " + detail.optInt("localPort") + " • alamat " + detail.optInt("addressCount");
        if ("HYBRID_PATH_PROBE".equals(type))
            return "Tes jaringan • " + safeToken(detail.optString("stage"));
        if ("HYBRID_AIRPLAY_ACCEPT".equals(type))
            return "AirPlay • TCP masuk";
        if ("HYBRID_CONTROL_END".equals(type))
            return "Hasil • " + safeToken(detail.optString("terminal"))
                + " • undangan " + detail.optInt("carPlayStartSessionsSent")
                + " • konfigurasi Wi-Fi " + detail.optInt("wifiConfigurationsSent")
                + " • TCP AirPlay " + yes(detail.optBoolean("airplayTcpAccepted"))
                + " • video " + yes(detail.optBoolean("videoReady"));
        if ("HU_WIRELESS_PHASE".equals(type)) {
            String stage = safeToken(detail.optString("stage"));
            if ("mfi_unavailable".equals(stage)) return "iAP2 siap • identitas aksesori MFi tidak tersedia";
            if (stage.isEmpty()) return null;
            return ("status".equals(detail.optString("kind")) ? "Status " : "Tahap ") + stage;
        }
        if ("USB_BT_STACK_READY".equals(type)
                && "hci_ready_before_wifi".equals(detail.optString("stage"))) {
            return "CM390 siap • penemuan dimulai sebelum pemeriksaan Wi-Fi";
        }
        if ("HU_WIFI_SETUP".equals(type)) {
            String reason = detail.optString("reason");
            if ("ap_not_enabled".equals(reason)) return "Hotspot HU belum aktif";
            if ("ap_config_unavailable".equals(reason)) return "Android tidak memberikan konfigurasi hotspot";
            if ("ap_security_unsupported".equals(reason)) return "Periksa mode keamanan hotspot HU";
            return "Periksa pengaturan hotspot HU";
        }
        if ("NETWORK_BACKEND_SELECTED".equals(type)) {
            String backend = detail.optString("backend");
            if ("android_wifi_softap".equals(backend)) return "Jaringan • hotspot HU";
            if ("android_wifi_p2p_go".equals(backend)) return "Jaringan • Wi-Fi Direct";
            return null;
        }
        if (!"USB_BT_HCI".equals(type)) return null;
        String stage = safeToken(detail.optString("stage"));
        if ("controller_ready".equals(stage) || "discoverability_check".equals(stage)) {
            int bonds = detail.optInt("bondedPeerCount", -1);
            String bondSummary = bonds >= 0 ? " • pasangan tersimpan " + bonds : "";
            String label = "controller_ready".equals(stage) ? "Adaptor siap" : "Pemeriksaan penemuan";
            return String.format(Locale.US, "USB %04X:%04X • %s • EIR %d • pindai %d • profil Realtek %s%s",
                    detail.optInt("deviceVid"), detail.optInt("devicePid"), label,
                    detail.optInt("eirWriteStatus", -1), detail.optInt("scanEnable", -1),
                    yes(detail.optBoolean("realtekSetupSelected")), bondSummary);
        }
        if ("authentication_complete".equals(stage) || "encryption_change".equals(stage)
                || "link_closed".equals(stage) || "outbound_failed".equals(stage)) {
            int status = detail.optInt("commandStatus", -1);
            boolean missingKey = status == 6 && ("authentication_complete".equals(stage)
                    || ("outbound_failed".equals(stage)
                        && "outbound_auth_failed".equals(detail.optString("eventType"))));
            return "Bluetooth • " + stage + " • status " + status
                    + (missingKey ? " • kunci pasangan tidak ditemukan atau sudah tidak cocok" : "");
        }
        if ("hci_start_failed".equals(stage) || "usb_transport_failed".equals(stage)
                || "rfcomm_connected".equals(stage)) return "Bluetooth • " + stage;
        return null;
    }

    private static String safeToken(String value) {
        if (value.isEmpty() || value.length() > 64) return "";
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (!(c >= 'a' && c <= 'z') && !(c >= 'A' && c <= 'Z')
                    && !(c >= '0' && c <= '9') && c != '_') return "";
        }
        return value;
    }

    private static String yes(boolean value) {
        return value ? "ya" : "tidak";
    }
}
