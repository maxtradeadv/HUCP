package local.headunit.diplay;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

/** Full-screen phase progress shown while waiting for the first CarPlay frame. */
final class ConnectionProgressView extends View {
    private static final int TOTAL_STEPS = 12;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF ring = new RectF();
    private Shader background;
    private Shader glow;
    private final float density;
    private float progress;
    private float targetProgress = 1f / TOTAL_STEPS;
    private int currentStep = 1;
    private final long startedAt = SystemClock.uptimeMillis();
    private String title = "Menyiapkan adaptor Bluetooth USB";
    private String detail = "Membuka koneksi CM390 atau CM591";
    private String probeAddress;

    ConnectionProgressView(Context context) { this(context, null); }

    ConnectionProgressView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        setClickable(true);
        setContentDescription("Menghubungkan CarPlay");
    }

    private float dp(float value) { return value * density; }

    private void drawWrappedCenteredText(Canvas canvas, String value, float centerX, float baseline, float maxWidth) {
        if (value == null || value.length() == 0) return;
        StringBuilder line = new StringBuilder();
        int lines = 0;
        float lineHeight = dp(18);
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '\n') {
                drawCenteredLine(canvas, line.toString(), centerX, baseline + lines * lineHeight);
                line.setLength(0);
                if (++lines >= 2) return;
                continue;
            }
            if (line.length() > 0 && paint.measureText(line.toString() + ch) > maxWidth) {
                drawCenteredLine(canvas, line.toString(), centerX, baseline + lines * lineHeight);
                line.setLength(0);
                if (++lines >= 2) return;
            }
            line.append(ch);
        }
        if (line.length() > 0 && lines < 2) drawCenteredLine(canvas, line.toString(), centerX, baseline + lines * lineHeight);
    }

    private void drawCenteredLine(Canvas canvas, String line, float centerX, float baseline) {
        canvas.drawText(line, centerX, baseline, paint);
    }

    void resetForAttempt() {
        progress = 0f;
        currentStep = 1;
        targetProgress = 1f / TOTAL_STEPS;
        title = "Menyiapkan adaptor Bluetooth USB";
        detail = "Membuka koneksi CM390 atau CM591";
        probeAddress = null;
        setContentDescription(title + ", tahap 1 / " + TOTAL_STEPS + ", " + detail);
        invalidate();
    }

    // Some upstream status messages are still in Chinese. Keep the local stage
    // description when a message has not been translated by the service yet.
    private static String localizedDetail(String message, String fallback) {
        if (message == null || message.isEmpty()) return fallback;
        for (int i = 0; i < message.length(); i++) {
            char c = message.charAt(i);
            if (c >= '\u4e00' && c <= '\u9fff') return fallback;
        }
        return message;
    }

    void setStage(String stage, String rawMessage) {
        String nextTitle = title;
        String nextDetail = detail;
        int nextStep = currentStep;
        boolean newAttempt = "CONNECT_START".equals(stage);
        if (newAttempt) {
            nextTitle = "Menyiapkan CarPlay nirkabel";
            nextDetail = "Menyiapkan adaptor Bluetooth USB";
            nextStep = 1;
            probeAddress = null;
        }
        else if ("PAIRING".equals(stage) || "PAIRING_CARPLAY".equals(stage)) {
            nextTitle = "Menunggu pemasangan Bluetooth";
            String bluetoothName = MainActivity.bluetoothName(getContext());
            nextDetail = ("PAIRING_CARPLAY".equals(stage)
                ? "Di iPhone, buka Pengaturan > Umum > CarPlay. Pilih\n"
                : "Di iPhone, buka Pengaturan > Bluetooth. Pilih\n") + bluetoothName;
            nextStep = 2;
        }
        else if ("BT_PHONE_INQUIRY".equals(stage)) {
            nextTitle = "Mencari iPhone";
            nextDetail = "HU akan mencoba terhubung otomatis. Konfirmasikan pemasangan pertama di iPhone.";
            nextStep = 2;
        }
        else if ("BT_PHONE_SELECT".equals(stage)) {
            nextTitle = "Memilih iPhone";
            nextDetail = "HU mendahulukan iPhone yang terakhir menampilkan CarPlay.";
            nextStep = 2;
        }
        else if ("BT_PHONE_CONNECT".equals(stage)) {
            nextTitle = "Menghubungkan iPhone";
            nextDetail = "Pada pemasangan pertama, konfirmasikan permintaan di iPhone.";
            nextStep = 2;
        }
        else if ("BT_PHONE_RECONNECT".equals(stage)) {
            nextTitle = "Menghubungkan kembali iPhone";
            nextDetail = "Biarkan Bluetooth iPhone tetap aktif.";
            nextStep = 2;
        }
        else if ("BT_PHONE_RETRY".equals(stage)) {
            nextTitle = "Memulihkan Bluetooth";
            nextDetail = localizedDetail(rawMessage, "HU akan mencoba lagi dengan iPhone yang tersimpan.");
            nextStep = 2;
        }
        else if ("CARKIT".equals(stage)) {
            nextTitle = "Membuka sesi kontrol iAP2";
            nextDetail = "Menghubungkan kontrol CarPlay melalui adaptor Bluetooth USB.";
            nextStep = 3;
        }
        else if ("WIFI_WAIT".equals(stage) || "WIFI_DIRECT_FALLBACK".equals(stage)) {
            nextTitle = "Menyiapkan jaringan HU";
            nextDetail = localizedDetail(rawMessage, "WIFI_DIRECT_FALLBACK".equals(stage)
                    ? "Wi-Fi Direct belum siap. Beralih ke hotspot HU."
                    : "Memeriksa alamat Wi-Fi HU.");
            nextStep = currentStep >= 3 ? 4 : 1;
        }
        else if ("WIFI_READY".equals(stage)) {
            nextTitle = "Jaringan HU siap";
            nextDetail = localizedDetail(rawMessage, "Menyiapkan jalur data untuk tampilan CarPlay.");
            nextStep = 5;
        }
        else if ("HYBRID_WIFI_HANDOFF".equals(stage)) {
            nextTitle = "Menyiapkan CarPlay via Wi-Fi";
            nextDetail = "Memulai layanan AirPlay agar iPhone dapat menemukan HU.";
            nextStep = 6;
        }
        else if ("IAP2_AUTH".equals(stage)) {
            nextTitle = "Memverifikasi aksesori CarPlay";
            nextDetail = "Bertukar informasi aksesori untuk autentikasi iAP2.";
            nextStep = 7;
        }
        else if ("AUTH_COMPLETE".equals(stage)) {
            nextTitle = "Memulai CarPlay nirkabel";
            nextDetail = localizedDetail(rawMessage, "Autentikasi iAP2 berhasil. Menunggu koneksi iPhone.");
            nextStep = 8;
        }
        else if ("PHONE_START".equals(stage)) {
            nextTitle = "Menunggu tampilan iPhone";
            probeAddress = null;
            if (rawMessage != null && rawMessage.startsWith("PHONE_PROBE http://")) {
                String candidate = rawMessage.substring("PHONE_PROBE ".length()).trim();
                if (candidate.length() <= 96 && candidate.endsWith(":7001") && candidate.indexOf(' ') < 0) {
                    probeAddress = candidate;
                }
            }
            nextDetail = probeAddress != null
                    ? "Permintaan CarPlay terkirim. Jika koneksi macet, periksa alamat di bawah."
                    : rawMessage != null && rawMessage.startsWith("PHONE_PROBE_UNAVAILABLE ")
                    ? localizedDetail(rawMessage.substring("PHONE_PROBE_UNAVAILABLE ".length()).trim(),
                            "Diagnostik jaringan tidak tersedia. Menunggu koneksi iPhone.")
                    : "Permintaan CarPlay terkirim. Menunggu iPhone terhubung lewat Wi-Fi.";
            nextStep = 9;
        }
        else if ("AIRPLAY_HANDSHAKE".equals(stage)) { probeAddress = null; nextTitle = "Membuka sesi AirPlay"; nextDetail = "iPhone terhubung lewat Wi-Fi. Menyesuaikan tampilan."; nextStep = 10; }
        else if ("AIRPLAY_ACTIVE".equals(stage)) { probeAddress = null; nextTitle = "Jalur video terhubung"; nextDetail = "Memproses gambar pertama dari CarPlay."; nextStep = 11; }
        else if ("VIDEO_READY".equals(stage)) { probeAddress = null; nextTitle = "CarPlay terhubung"; nextDetail = "Menampilkan CarPlay di HU."; nextStep = 12; }
        else if ("IAP2_CHANNEL_CLOSED_WIFI_WAIT".equals(stage) || "USB_DETACHED_WIFI_WAIT".equals(stage)) { nextTitle = "Beralih ke Wi-Fi"; nextDetail = "Jalur Bluetooth RFCOMM ditutup. Memeriksa koneksi AirPlay lewat Wi-Fi."; nextStep = 9; }
        else if ("AIRPLAY_ENDED".equals(stage)) { nextTitle = "iPhone mengakhiri tampilan"; nextDetail = "Sesi CarPlay telah berakhir."; }
        else if ("FAILED".equals(stage)) { probeAddress = null; nextTitle = "Koneksi belum selesai"; nextDetail = "Periksa izin USB, pasangan Bluetooth dan Wi-Fi. Lihat Diagnostik koneksi untuk detail."; }
        else if ("DISCONNECTED".equals(stage)) { probeAddress = null; nextTitle = "Koneksi terputus"; nextDetail = "Pastikan adaptor USB terpasang dan Bluetooth serta Wi-Fi iPhone aktif."; }
        else if ("STOPPED".equals(stage)) { probeAddress = null; nextTitle = "Koneksi dihentikan"; nextDetail = "Tekan Hubungkan saat adaptor, Bluetooth dan Wi-Fi sudah siap."; }
        title = nextTitle;
        detail = nextDetail;
        currentStep = newAttempt ? nextStep : Math.max(currentStep, nextStep);
        if (newAttempt) {
            progress = 0f;
            targetProgress = currentStep / (float) TOTAL_STEPS;
        } else {
            targetProgress = Math.max(targetProgress, currentStep / (float) TOTAL_STEPS);
        }
        setContentDescription(title + ", tahap " + currentStep + " / " + TOTAL_STEPS + ", " + detail + (probeAddress == null ? "" : ", " + probeAddress));
        invalidate();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        background = new LinearGradient(0, 0, width, height,
                new int[]{0xff0d1b2c, 0xff07111e, 0xff03070e}, null, Shader.TileMode.CLAMP);
        glow = new RadialGradient(width * .5f, height * .44f, Math.max(width, height) * .52f,
                new int[]{0x3313a5c3, 0x1121758d, 0x00030a12}, null, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final float width = getWidth(), height = getHeight();
        final float cx = width * .5f, cy = height * .5f;
        paint.setShader(background);
        canvas.drawRect(0, 0, width, height, paint);
        paint.setShader(glow);
        canvas.drawRect(0, 0, width, height, paint);
        paint.setShader(null);

        float cardWidth = Math.min(width - dp(36), dp(470));
        float cardHeight = Math.min(dp(380), height - dp(24));
        RectF card = new RectF(cx - cardWidth / 2, cy - cardHeight / 2,
                cx + cardWidth / 2, cy + cardHeight / 2);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xe8111d2c);
        canvas.drawRoundRect(card, dp(24), dp(24), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1));
        paint.setColor(0x4439c4df);
        canvas.drawRoundRect(card, dp(24), dp(24), paint);
        paint.setStyle(Paint.Style.FILL);

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        paint.setTextSize(dp(11));
        paint.setColor(0xff64cbe0);
        canvas.drawText("DIPLAY  ·  CM390 / CM591  ·  CARPLAY NIRKABEL", cx, card.top + dp(30), paint);

        final long now = SystemClock.uptimeMillis();
        float delta = targetProgress - progress;
        if (Math.abs(delta) > .002f) progress += delta * .11f;
        else progress = targetProgress;
        float radius = dp(55);
        float ringCy = cy - dp(39);
        ring.set(cx - radius, ringCy - radius, cx + radius, ringCy + radius);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(7));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0xff223548);
        canvas.drawArc(ring, -90, 360, false, paint);
        paint.setColor(0xff36c2dc);
        canvas.drawArc(ring, -90, Math.max(8, progress * 360f), false, paint);
        paint.setColor(0xffb6f3ff);
        float rotation = ((now - startedAt) * .09f) % 360f;
        canvas.drawArc(ring, rotation, 27f, false, paint);
        paint.setStyle(Paint.Style.FILL);

        paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        paint.setTextSize(dp(13));
        paint.setColor(0xff83a0b7);
        canvas.drawText("Tahap " + currentStep + " / " + TOTAL_STEPS, cx, ringCy + radius + dp(24), paint);
        paint.setTextSize(dp(20));
        paint.setColor(0xfff0f6fc);
        canvas.drawText(title, cx, ringCy + radius + dp(60), paint);
        paint.setTypeface(android.graphics.Typeface.create("sans-serif", 0));
        if (probeAddress != null) {
            paint.setTextSize(dp(11));
            paint.setColor(0xff83a0b7);
            canvas.drawText("Alamat diagnostik jaringan", cx, ringCy + radius + dp(84), paint);
            float boxWidth = Math.min(cardWidth - dp(40), dp(430));
            float boxTop = ringCy + radius + dp(94);
            RectF addressBox = new RectF(cx - boxWidth / 2, boxTop, cx + boxWidth / 2, boxTop + dp(38));
            paint.setColor(0xff102b3a);
            canvas.drawRoundRect(addressBox, dp(10), dp(10), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            paint.setColor(0xff28728a);
            canvas.drawRoundRect(addressBox, dp(10), dp(10), paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setTypeface(android.graphics.Typeface.create("monospace", 0));
            float textSize = dp(15);
            paint.setTextSize(textSize);
            while (textSize > dp(10) && paint.measureText(probeAddress) > boxWidth - dp(20)) {
                textSize -= dp(1);
                paint.setTextSize(textSize);
            }
            paint.setColor(0xffdffaff);
            float baseline = addressBox.centerY() - (paint.ascent() + paint.descent()) / 2f;
            canvas.drawText(probeAddress, cx, baseline, paint);
            paint.setTypeface(android.graphics.Typeface.create("sans-serif", 0));
            paint.setTextSize(dp(10));
            paint.setColor(0xff8199ad);
            canvas.drawText("Jika koneksi macet, buka alamat ini di Safari pada iPhone.", cx, addressBox.bottom + dp(20), paint);
        } else {
            paint.setTextSize(dp(13));
            paint.setColor(0xffa4b6c7);
            drawWrappedCenteredText(canvas, detail, cx, ringCy + radius + dp(86), cardWidth - dp(40));
        }
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStyle(Paint.Style.FILL);
        if (getVisibility() == VISIBLE) postInvalidateDelayed(50);
    }
}
