package id.hu.cm390;

import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbRequest;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.TimeoutException;

final class UsbEventReader {
    private UsbEventReader() {}

    static void await(UsbDeviceConnection connection, UsbRequest request, ByteBuffer buffer,
                      long timeoutMs, String tag) throws IOException {
        if (Build.VERSION.SDK_INT >= 26) {
            Api26.await(connection, request, buffer, timeoutMs, tag);
            return;
        }
        Main.check(request.queue(buffer, buffer.remaining()), tag + " queue");
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable cancel = request::cancel;
        handler.postDelayed(cancel, timeoutMs);
        try {
            Main.check(connection.requestWait() == request && buffer.position() > 0,
                    tag + " IRQ kosong / timeout");
        } finally {
            handler.removeCallbacks(cancel);
        }
    }

    private static final class Api26 {
        static void await(UsbDeviceConnection connection, UsbRequest request, ByteBuffer buffer,
                          long timeoutMs, String tag) throws IOException {
            Main.check(request.queue(buffer), tag + " queue");
            try {
                Main.check(connection.requestWait(timeoutMs) == request, tag + " IRQ");
            } catch (TimeoutException e) {
                request.cancel();
                throw new IOException(tag + " timeout IRQ", e);
            }
        }
    }
}
