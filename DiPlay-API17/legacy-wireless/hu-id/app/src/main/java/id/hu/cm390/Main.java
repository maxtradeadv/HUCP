package id.hu.cm390;
import android.app.*;
import android.content.*;
import android.hardware.usb.*;
import android.os.*;
import android.widget.*;
import com.shilapi.xcertplay.usbbt.UsbBtBluetoothAdapter;
import com.shilapi.xcertplay.transport.BlockingDuplexByteStream;
import kotlin.Unit;
import java.io.*;
import java.util.*;


public class Main extends Activity {
 UsbManager usb;
 UsbDevice dev;
 private AlertDialog pairingDialog;
 TextView log,status;
 Button start,stop;
 ScrollView scroll;

 volatile boolean cancel;
 boolean busy,waiting;
 String output;
 static final String AUTH="id.hu.diplay.wireless.GRANT";
 void show(String s){runOnUiThread(()->{log.append(s.replace("true","ya").replace("false","tidak")+"\n");scroll.post(()->scroll.fullScroll(130));});}
 void state(String s){runOnUiThread(()->status.setText(s));}
 Button button(LinearLayout bar,String s,Runnable r){
  Button b=new Button(this); b.setText(s);b.setAllCaps(false); b.setOnClickListener(v->r.run());
  bar.addView(b,new LinearLayout.LayoutParams(0,-2,1));return b;
 }
 TextView label(android.view.ViewGroup box,int size,int color){
  TextView t=new TextView(this);t.setTextSize(size);t.setTextColor(color);box.addView(t);return t;
 }
 private DiagnosticApp diagnostics() {
  return (DiagnosticApp) getApplication();
 }

 @Override public void onCreate(Bundle savedState) {
  super.onCreate(savedState);
  if (savedState != null) output = savedState.getString("pendingReport");
  diagnostics().stage("Main.onCreate: tampilan");
  try {
   createScreen();
   diagnostics().stage("Tampilan siap");
  } catch (RuntimeException | LinkageError error) {
   diagnostics().recordFailure(error);
   LinearLayout recovery = new LinearLayout(this);
   recovery.setOrientation(LinearLayout.VERTICAL);
   TextView report = new TextView(this);
   report.setText("Gagal membuka tampilan CM390.\n" + diagnostics().lastFailure());
   ScrollView reportScroll = new ScrollView(this);
   reportScroll.addView(report);
   recovery.addView(reportScroll, new LinearLayout.LayoutParams(-1, 0, 1));
   Button export = new Button(this);
   export.setText("Simpan log");
   export.setOnClickListener(v -> saveReport(report.getText().toString()));
   recovery.addView(export);
   setContentView(recovery);
  }
 }

 private void createScreen() {
  LinearLayout box = new LinearLayout(this);
  box.setOrientation(LinearLayout.VERTICAL);
  box.setPadding(26, 14, 26, 12);
  box.setBackgroundColor(0xff0b1725);
  label(box, 21, 0xffe6f2ff).setText("DiPlay Wireless  •  CM390");
  status = label(box, 17, 0xff64e3c3);
  status.setText("Colok CM390 dan tutup aplikasi lain yang menggunakan dongle.");
  useHotspot = new CheckBox(this);
  useHotspot.setText("Gunakan hotspot HU (hapus centang untuk Wi-Fi Direct)");
  useHotspot.setChecked(true);
  box.addView(useHotspot);
  LinearLayout bar = new LinearLayout(this);
  box.addView(bar);
  start = button(bar, "Pasangkan", this::begin);
  stop = button(bar, "Stop", () -> {
   cancel = true;
   if (waiting) finishRun();
  });
  stop.setEnabled(false);
  button(bar, "Simpan log", this::save);
  scroll = new ScrollView(this);
  box.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
  log = label(scroll, 15, 0xffcedfec);
  log.setTypeface(android.graphics.Typeface.MONOSPACE);
  setContentView(box);
  log.setText(Build.MODEL + " | Android " + Build.VERSION.RELEASE
    + " (API " + Build.VERSION.SDK_INT + ")\n");
  log.append("Cari DiPlay-HU di Pengaturan > Umum > CarPlay. Cocokkan kode di kedua layar.\n");
  String previousCrash = diagnostics().lastFailure();
  if (!previousCrash.isEmpty()) {
   log.append("\nLaporan crash terakhir\n" + previousCrash + "\n");
  }
 }
 void save(){
  String previousCrash = diagnostics().lastFailure();
  String visible = log.getText().toString();
  if (!previousCrash.isEmpty() && !visible.contains(previousCrash)) {
   visible += "\nLaporan crash terakhir\n" + previousCrash;
  }
  saveReport(visible);
 }
 void saveReport(String report) {
  output = report;
  try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/plain").putExtra(Intent.EXTRA_TITLE,"DiPlay-HU.txt"),7);}
  catch(Exception e){fallback();}
 }
 void fallback(){
  try {
   File dir = getExternalFilesDir(null);
   if (dir == null) dir = getFilesDir();
   File file = new File(dir, "DiPlay-HU.txt");
   try (FileOutputStream out = new FileOutputStream(file)) {
    out.write(output.getBytes("UTF-8"));
   }
   Toast.makeText(this, "Log • " + file, Toast.LENGTH_LONG).show();
  } catch (Exception error) {
   Toast.makeText(this, "Gagal menyimpan log • " + error, Toast.LENGTH_LONG).show();
  }
 }
 @Override protected void onSaveInstanceState(Bundle state) {
  super.onSaveInstanceState(state);
  if (output != null) state.putString("pendingReport", output);
 }

 @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
  super.onActivityResult(requestCode, resultCode, data);
  if (requestCode != 7 || resultCode != RESULT_OK || data == null || output == null) return;
  try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
   if (out == null) throw new IOException("Dokumen tidak bisa dibuka");
   out.write(output.getBytes("UTF-8"));
   Toast.makeText(this, "Log tersimpan.", Toast.LENGTH_SHORT).show();
  } catch (Exception error) {
   fallback();
  }
 }
 private BroadcastReceiver permissionReceiver;
 private PendingIntent permissionIntent;

 @Override protected void onDestroy() {
  cancel = true;
  if (pairingDialog != null) pairingDialog.dismiss();
  closeNetworkTrial();
  releasePermissionRequest();
  super.onDestroy();
 }

 private void requestUsbPermission() {
  diagnostics().stage("Meminta izin USB");
  permissionReceiver = new BroadcastReceiver() {
   @Override public void onReceive(Context context, Intent intent) {
    if (!waiting || !AUTH.equals(intent.getAction())
      || !dev.equals(intent.getParcelableExtra(UsbManager.EXTRA_DEVICE))) return;
    waiting = false;
    releasePermissionRequest();
    if (usb.hasPermission(dev)) launch();
    else fail("Izin USB ditolak");
   }
  };
  IntentFilter filter = new IntentFilter(AUTH);
  if (Build.VERSION.SDK_INT >= 33) {
   registerReceiver(permissionReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
  } else {
   registerReceiver(permissionReceiver, filter);
  }
  int flags = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
  permissionIntent = PendingIntent.getBroadcast(this, 0,
    new Intent(AUTH).setPackage(getPackageName()), flags | PendingIntent.FLAG_CANCEL_CURRENT);
  waiting = true;
  state("Menunggu izin USB");
  usb.requestPermission(dev, permissionIntent);
 }

 private void releasePermissionRequest() {
  if (permissionReceiver != null) {
   try {
    unregisterReceiver(permissionReceiver);
   } catch (IllegalArgumentException ignored) {
    // Registration can fail before the receiver is attached.
   }
   permissionReceiver = null;
  }
  if (permissionIntent != null) {
   permissionIntent.cancel();
   permissionIntent = null;
  }
 }

 void finishRun() {
  runOnUiThread(() -> {
   closeNetworkTrial();
   busy = waiting = false;
   releasePermissionRequest();
   if (isDestroyed()) return;
   start.setEnabled(true);
   stop.setEnabled(false);
   if (pairingDialog != null) pairingDialog.dismiss();
   useHotspot.setEnabled(true);
   getWindow().clearFlags(128);
   if (cancel) state("Koneksi dihentikan");
  });
 }
 void fail(String s){state("Koneksi belum siap");show("GAGAL • "+s);finishRun();}
 void begin(){
  if(busy)return;busy=true;cancel=false;dev=null;useHotspot.setEnabled(false);start.setEnabled(false);stop.setEnabled(true);getWindow().addFlags(128);
  log.setText("");state("Memeriksa USB");
  show(Build.MODEL+" / "+Build.HARDWARE+" / Android "+Build.VERSION.RELEASE+" API "+Build.VERSION.SDK_INT);
  show("Fitur sistem • USB host "+getPackageManager().hasSystemFeature("android.hardware.usb.host")+" / Wi-Fi Direct "+getPackageManager().hasSystemFeature("android.hardware.wifi.direct"));
  show("CM390 • firmware sementara otomatis jika ROM cocok");
  try{
   diagnostics().stage("Membaca daftar USB");
   usb = (UsbManager) getSystemService(USB_SERVICE);
   check(usb != null, "Layanan USB tidak tersedia");
   for(UsbDevice d:usb.getDeviceList().values()){
    int v=d.getVendorId(),p=d.getProductId();show(String.format("USB %04X:%04X",v,p));
    if((v==0x2b89||v==0x0bda)&&(p==0x6275||p==0x8761||p==0x8771||(v==0x0bda&&p==0xa728))){
     if(dev!=null)throw new IOException("Lepas adaptor Bluetooth tambahan");dev=d;
    }
   }
   if(dev==null)throw new IOException("ID USB CM390 belum dikenali. Simpan log.");
   if(usb.hasPermission(dev))launch();
   else requestUsbPermission();
  } catch (Exception | LinkageError error) {
   reportUnexpectedFailure(error);
   fail(error.toString());
  }
 }
 private void reportUnexpectedFailure(Throwable error) {
  if (error instanceof RuntimeException || error instanceof LinkageError) {
   diagnostics().recordFailure(error);
  }
 }

 private CheckBox useHotspot;
 private WifiTrial wifi;


 private void closeNetworkTrial() {
  if (wifi != null) {
   wifi.close();
   wifi = null;
  }

 }
 private void launch() {
  new Thread(this::runTest, "DiPlayCM390").start();
  if (useHotspot.isChecked()) {
   show("Mode hotspot HU • sambungkan Wi-Fi iPhone ke hotspot HU.");

   return;
  }
  wifi = new WifiTrial(this);
  if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != 0) {
   show("Izinkan lokasi untuk memeriksa Wi-Fi Direct.");
   try {
    requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION}, 55);
   } catch (RuntimeException error) {
    show("Izin lokasi gagal • " + error);
   }
  } else wifi.start();
 }

 @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] grants) {
  super.onRequestPermissionsResult(code, permissions, grants);
  if (code != 55 || !busy || cancel || wifi == null) return;
  if (grants.length > 0 && grants[0] == 0) wifi.start();
  else show("Izin lokasi ditolak • tes Wi-Fi Direct dilewati.");
 }
 static void check(boolean ok, String detail) throws IOException {
  if (!ok) throw new IOException(detail);
 }

 private volatile boolean transportFailed;
 private volatile boolean encrypted;
 private volatile boolean channelReady;

 private final UsbBtBluetoothAdapter.Listener listener = new UsbBtBluetoothAdapter.Listener() {
  @Override public boolean onIncomingStream(String address, BlockingDuplexByteStream stream) {
   if (cancel) return false;
   channelReady = true;
   show("Kanal RFCOMM terenkripsi terbuka. Proyeksi memerlukan autentikasi MFi.");
   state("Bluetooth terhubung • kanal RFCOMM aktif");
   return true;
  }

  @Override public void onFailure(String reason) {
   if (!cancel) {
    show("Koneksi Bluetooth gagal • " + reason);
    transportFailed = true;
   }
  }

  @Override public void onSecurityResult(String stage, int statusCode, int eventCode, String outcome) {
   show("Bluetooth • " + stage + " • status " + statusCode + " • " + outcome);
   if ("link_closed".equals(stage)) {
    encrypted = channelReady = false;
    show("Tautan terputus • periksa daftar pasangan pada iPhone.");
   }
   if ("encryption_change".equals(stage)) {
    encrypted = statusCode == 0 && "enabled".equals(outcome);
    if (!encrypted) channelReady = false;
   }
  }
 };

 private void confirmCode(int code, kotlin.jvm.functions.Function1<? super Boolean, Unit> confirm) {
  runOnUiThread(() -> {
   if (cancel || !busy || isFinishing() || isDestroyed()) {
    confirm.invoke(false);
    return;
   }
   if (pairingDialog != null) pairingDialog.dismiss();
   java.util.concurrent.atomic.AtomicBoolean answered = new java.util.concurrent.atomic.AtomicBoolean();
   AlertDialog dialog = new AlertDialog.Builder(this)
     .setTitle("Cocokkan kode dengan iPhone")
     .setMessage(String.format(Locale.US, "%06d", code))
     .setPositiveButton("Sama, pasangkan", (d, which) -> {
      if (answered.compareAndSet(false, true)) confirm.invoke(true);
     })
     .setNegativeButton("Tolak", null)
     .create();
   dialog.setOnDismissListener(d -> {
    if (answered.compareAndSet(false, true)) confirm.invoke(false);
    if (pairingDialog == dialog) pairingDialog = null;
   });
   pairingDialog = dialog;
   dialog.show();
   status.postDelayed(() -> {
    if (pairingDialog == dialog) dialog.dismiss();
   }, 29000);
  });
 }

 private void runTest() {
  transportFailed = encrypted = channelReady = false;
  diagnostics().stage("Inisialisasi Bluetooth DiPlay");
  state("Menyiapkan CM390 dan firmware");
  UsbDeviceConnection connection = null;
  try {
   connection = usb.openDevice(dev);
   check(connection != null, "USB tidak dapat dibuka");
   try (UsbBtBluetoothAdapter host = new UsbBtBluetoothAdapter(
           getApplicationContext(), dev, connection, "DiPlay-HU", 1, false, true, listener)) {
    host.setPairingUi((address, code, answer) -> confirmCode(code, answer));
    host.start(false, null);
    show("DiPlay-HU • EIR " + host.getEirWriteStatus() + " • pemindaian " + host.getScanEnable());
    check(host.getEirWriteStatus() == 0, "Pengumuman Bluetooth gagal");
    check(host.getScanEnable() == 3, "Mode penemuan Bluetooth belum siap");
    show("Pilih DiPlay-HU di Pengaturan > Umum > CarPlay pada iPhone.");
    int previous = -1;
    long deadline = SystemClock.elapsedRealtime() + 120000;
    while (!cancel && !transportFailed) {
     int count = host.bondedPeerAddresses().size();
     if (previous != count) {
      show("Pasangan Bluetooth tersimpan • " + count);
      previous = count;
     }
     long remaining = deadline - SystemClock.elapsedRealtime();
     if (remaining <= 0 && !encrypted && !channelReady) break;
     if (!channelReady) {
      state(encrypted ? "Tautan Bluetooth terenkripsi" :
         "Menunggu iPhone • " + ((remaining + 999) / 1000) + " detik");
     }
     Thread.sleep(500);
    }
    if (!cancel) state(transportFailed ? "Koneksi terputus • simpan log" : "Waktu pemasangan habis");
    if (!transportFailed) host.stopDiscoveryForHandoff();
   }
  } catch (Exception | LinkageError error) {
   reportUnexpectedFailure(error);
   show("Bluetooth gagal • " + error);
   state("Koneksi terhenti • simpan log");
  } finally {
   if (connection != null) connection.close();
   finishRun();
  }
 }
}
