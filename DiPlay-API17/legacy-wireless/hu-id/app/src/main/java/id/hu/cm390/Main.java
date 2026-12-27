package id.hu.cm390;
import android.app.*;
import android.content.*;
import android.hardware.usb.*;
import android.os.*;
import android.widget.*;
import java.nio.*;
import java.io.*;
import java.util.*;


public class Main extends Activity {
 UsbManager usb;
 UsbDevice dev;
 UsbDeviceConnection link;
 UsbEndpoint irq;
 TextView log,status;
 Button start,stop;
 ScrollView scroll;
 CheckBox patch;
 volatile boolean cancel;
 boolean busy,waiting,allow;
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
  label(box, 21, 0xffe6f2ff).setText("DiPlay Wireless  •  Uji CM390");
  status = label(box, 17, 0xff64e3c3);
  status.setText("Tutup DiPlay dan colok CM390 sebelum mulai.");
  patch = new CheckBox(this);
  patch.setText("Izinkan firmware sementara jika ROM cocok");
  patch.setChecked(true);
  box.addView(patch);
  useHotspot = new CheckBox(this);
  useHotspot.setText("Uji hotspot HU (matikan pilihan ini untuk Wi-Fi Direct)");
  useHotspot.setChecked(true);
  box.addView(useHotspot);
  LinearLayout bar = new LinearLayout(this);
  box.addView(bar);
  start = button(bar, "Mulai tes", this::begin);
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
  log.append("Cari DiPlay-HU di Pengaturan > Umum > CarPlay. Uji visibilitas saja.\n");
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
   patch.setEnabled(true);
   useHotspot.setEnabled(true);
   getWindow().clearFlags(128);
   if (cancel) state("Tes dihentikan");
  });
 }
 void fail(String s){state("Tes belum selesai");show("GAGAL • "+s);finishRun();}
 void begin(){
  if(busy)return;busy=true;cancel=false;dev=null;allow=patch.isChecked();patch.setEnabled(false);useHotspot.setEnabled(false);start.setEnabled(false);stop.setEnabled(true);getWindow().addFlags(128);
  log.setText("");state("Memeriksa USB");
  show(Build.MODEL+" / "+Build.HARDWARE+" / Android "+Build.VERSION.RELEASE+" API "+Build.VERSION.SDK_INT);
  show("Fitur sistem • USB host "+getPackageManager().hasSystemFeature("android.hardware.usb.host")+" / Wi-Fi Direct "+getPackageManager().hasSystemFeature("android.hardware.wifi.direct"));
  show("Manual CM390 • RTL8761BUV | Firmware diizinkan "+allow);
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
 private HotspotTrial hotspot;

 private void closeNetworkTrial() {
  if (wifi != null) {
   wifi.close();
   wifi = null;
  }
  if (hotspot != null) {
   hotspot.close();
   hotspot = null;
  }
 }
 private void launch() {
  new Thread(this::runTest, "DiPlayCM390").start();
  if (useHotspot.isChecked()) {
   show("Mode hotspot HU • sambungkan iPhone ke hotspot, lalu buka alamat uji di Safari.");
   hotspot = new HotspotTrial(this);
   hotspot.start();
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
 static int u(byte[] a,int n){return a[n]&255;}
 static int word(byte[] a,int n){return u(a,n)+256*u(a,n+1);}
 static void check(boolean ok,String s)throws IOException{if(!ok)throw new IOException(s);}
 byte[] cmd(int op,byte... data)throws Exception{
  String tag=String.format("HCI %04X",op);
  byte[] packet=new byte[data.length+3];packet[0]=(byte)op;packet[1]=(byte)(op>>8);packet[2]=(byte)data.length;System.arraycopy(data,0,packet,3,data.length);
  int sent=link.controlTransfer(0x20,0,0,0,packet,packet.length,2000);
  check(sent==packet.length,tag+" USB OUT "+sent);
  long end=SystemClock.elapsedRealtime()+3500;
  ByteBuffer buf=ByteBuffer.allocateDirect(512);
  UsbRequest request=new UsbRequest();try{
   check(request.initialize(link,irq),tag+" init IRQ");
   while(true){
    long left=end-SystemClock.elapsedRealtime();check(left>0,tag+" timeout");
    ((Buffer)buf).clear();
    UsbEventReader.await(link, request, buf, left, tag);
    byte[] a=new byte[buf.position()];((Buffer)buf).flip();buf.get(a);
    if(a.length<6||a[0]!=14||word(a,3)!=op)continue;
    check(a.length>=2+u(a,1)&&u(a,1)>=4,tag+" event terpotong");
    check(a[5]==0,tag+" status "+u(a,5));return Arrays.copyOfRange(a,5,2+u(a,1));
   }
  }finally{request.close();}
 }
 byte[] version()throws Exception{
  byte[] v=cmd(0x1001);check(v.length==9,"Versi tidak lengkap");
  show(String.format("HCI %02X rev %04X • vendor %04X • LMP %02X sub %04X",u(v,1),word(v,2),word(v,5),u(v,4),word(v,7)));return v;
 }
 byte[] asset(String name)throws Exception{
  try(InputStream in=getAssets().open("rtl8761bu_"+name);ByteArrayOutputStream out=new ByteArrayOutputStream()){
   byte[] b=new byte[4096];int n;while((n=in.read(b))>0)out.write(b,0,n);return out.toByteArray();
  }
 }
 void firmware(byte[] v)throws Exception{
  check(word(v,5)==93,"Manufacturer bukan Realtek. Tes dihentikan.");
  if(word(v,7)!=0x8761||word(v,2)!=11||u(v,1)!=10){
   show("Tidak cocok dengan ROM awal 8761BU. Mungkin sudah dipatch. Firmware dilewati.");return;
  }
  byte[] r=cmd(0xfc6d);check(r.length==2,"ROM tidak lengkap");int rom=u(r,1);show("Profil rtl8761bu • ROM "+rom);
  if(!allow){show("ROM awal terdeteksi. Jika tes gagal, ulang dengan izin firmware.");return;}
  check(rom<2,"ROM tidak tercakup");
  byte[] f=asset("fw"),cfg=asset("config");
  check(f.length==44484&&word(f,12)==2&&word(f,14+2*rom)==rom+1&&u(f,f.length-7)==14,"Profil firmware berbeda");
  int size=word(f,18+2*rom),off=ByteBuffer.wrap(f).order(ByteOrder.LITTLE_ENDIAN).getInt(22+4*rom);
  byte[] img=new byte[size+cfg.length];System.arraycopy(f,off,img,0,size);System.arraycopy(f,8,img,size-4,4);System.arraycopy(cfg,0,img,size,cfg.length);
  state("Memuat RAM dongle • jangan cabut");
  for(int k=0;k<=img.length/252;k++){
   int n=Math.min(252,img.length-k*252),idx=k==0?0:(k-1)%127+1;
   byte[] p=new byte[n+1];p[0]=(byte)(idx|(n<252?128:0));System.arraycopy(img,k*252,p,1,n);
   byte[] ack=cmd(0xfc20,p);check(ack.length==2&&(ack[1]&127)==idx,"ACK fragmen "+k);
  }
  Thread.sleep(250);check(!Arrays.equals(version(),v),"Versi tetap setelah patch");show("Firmware RAM • versi berubah");
 }
 void runTest(){
  UsbInterface face=null;boolean reset=false;irq=null;
  try{
   diagnostics().stage("Tes USB HCI");
   state("Menguji pengontrol");show("Izin USB OK");link=usb.openDevice(dev);check(link!=null,"openDevice");
   for(int i=0;i<dev.getInterfaceCount()&&irq==null;i++){
    UsbInterface f=dev.getInterface(i);
    if(f.getInterfaceClass()!=224||f.getInterfaceSubclass()!=1||f.getInterfaceProtocol()!=1)continue;
    for(int j=0;j<f.getEndpointCount();j++){
     UsbEndpoint ep=f.getEndpoint(j);if(ep.getType()==3&&ep.getDirection()==128){irq=ep;face=f;break;}
    }
   }
   check(face!=null,"Interface Bluetooth HCI tidak ditemukan");check(link.claimInterface(face,true),"Interface sibuk. Tutup DiPlay.");
   show("Interface "+face.getId()+" • IRQ "+irq.getAddress());cmd(0x0c03);reset=true;show("HCI Reset OK");
   firmware(version());if(cancel)return;
   byte[] addr=cmd(0x1009);check(addr.length==7,"Alamat tidak lengkap");
   show(String.format("BD_ADDR **:**:**:**:%02X:%02X",addr[2],addr[1]));
   byte[] name="DiPlay-HU".getBytes("US-ASCII");
   cmd(0x0c13, Arrays.copyOf(name, 248));
   cmd(0x0c24, (byte) 8, (byte) 4, (byte) 32);
   cmd(0x0c45, (byte) 2);
   byte[] eir = new byte[241];
   try (DataInputStream in = new DataInputStream(getAssets().open("diplay_eir"))) {
    in.readFully(eir, 1, 69);
   }
   cmd(0x0c52, eir);
   show("Profil penemuan DiPlay aktif • DiPlay-HU");
   if(cancel)return;
   cmd(0x0c1a,(byte)3);byte[] s=cmd(0x0c19);check(s.length>=2,"Pembacaan status pemindaian kosong");
   show(String.format("Scan 0x%02X • Inquiry %b • Page %b",s[1],(s[1]&1)!=0,(s[1]&2)!=0));check(s[1]==3,"Scan belum aktif");
   show("Cari DiPlay-HU di CarPlay dan Bluetooth. Catat hasilnya tanpa memasangkan.");
   for(int t=120;t>0&&!cancel;t--){state("DiPlay-HU   •   "+t+" detik   •   Bluetooth klasik");Thread.sleep(1000);}
   state("Tes selesai • simpan log");
  }catch(Exception | LinkageError e){reportUnexpectedFailure(e);show("GAGAL • "+e);state("Tes terhenti • lihat log");}
  finally{
   if(link!=null){
    if(reset)try{cmd(0x0c1a,(byte)0);cmd(0x0c03);show("Scan dimatikan • reset OK");}catch(Exception e){show("Cabut dongle untuk reset • "+e);}
    if(face!=null)try{link.releaseInterface(face);}catch(Exception ignored){}link.close();link=null;
   }
   finishRun();
  }
 }
}
