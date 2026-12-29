package local.headunit.diplay;
import android.app.*;import android.os.*;import android.content.*;import android.hardware.usb.*;import android.view.*;import android.widget.*;
import android.graphics.drawable.*;
import com.shilapi.xcertplay.airplay.CarPlayMediaButton;
import com.shilapi.xcertplay.usbbt.LinkKeyStore;
import java.io.*;import java.net.*;import java.util.*;import java.util.concurrent.*;import org.json.*;

/** API17 external USB Bluetooth plus Wi-Fi CarPlay connection panel. */
public class MainActivity extends Activity {
 static final String PREF_BLUETOOTH_NAME="bluetooth_name",PREF_BT_EIR_PROFILE="bluetooth_eir_profile";static final String DEFAULT_BLUETOOTH_NAME="HUPLAY";static final long CONNECT_QUEUE_TIMEOUT_MS=20000;
 static boolean isValidBluetoothName(String value){if(value==null)return false;String name=value.trim();if(name.length()==0)return false;int bytes=0;for(int i=0;i<name.length();i++){char c=name.charAt(i);if(Character.isISOControl(c)||(c>=0xd800&&c<=0xdfff))return false;bytes+=c<=0x7f?1:c<=0x7ff?2:3;if(bytes>32)return false;}return true;}
 static String bluetoothName(Context context){String value=context.getSharedPreferences("hybrid_settings",MODE_PRIVATE).getString(PREF_BLUETOOTH_NAME,DEFAULT_BLUETOOTH_NAME);if("DiPlay Hybrid".equals(value)||"DiPlay-HU".equals(value))value=DEFAULT_BLUETOOTH_NAME;return isValidBluetoothName(value)?value.trim():DEFAULT_BLUETOOTH_NAME;}
 static int bluetoothEirProfile(Context context,boolean carPlayDefault){return context.getSharedPreferences("hybrid_settings",MODE_PRIVATE).getInt(PREF_BT_EIR_PROFILE,carPlayDefault?1:0)==1?1:0;}
 static final String PREF_USB_BT_PEER = "usb_bt_remembered_peer";
 static final String EXTRA_FORCE_SOFTAP = "force_softap";
 static final String EXTRA_UNAVAILABLE_IPHONES = "unavailable_iphones";
 static final String EXTRA_COLD_HANDOFF_PEER = "cold_handoff_peer";
 static volatile MainActivity active;final Handler uiHandler=new Handler();boolean resumed,connectPending,permissionPending,maintenance,startupBuilding=true,uiBuilt,portReceiverRegistered,splashFrameLogged;String connectionId="";long requestStartedAt,vpnPromptAt,vpnWaitMs,connectPendingSince;
 private static final String USB_BT_PERMISSION_ACTION="local.headunit.diplay.USB_BT_PERMISSION";
 private static final long BOOT_USB_BT_POLL_MS=1200L;
 private static final long BOOT_AUTO_CONNECT_WINDOW_MS=180000L;
 private static final long BOOT_AUTO_RETRY_DELAY_MS=3000L;
 private static final long RUNTIME_RECONNECT_POLL_MS=100L;
 private static final String USB_ATTACH_TOKEN_KEY="usbAttachToken";
 private static final String USB_ATTACH_STOPPED_KEY="usbAttachStopped";
 private boolean canReviewWifi;
 private enum WifiPurpose {
  SETTINGS, CONNECT;
  boolean connecting() { return this != SETTINGS; }
 }
 private int wifiSetupRequest;
 private static final String WIFI_REVIEW_FAILURE = "IOException: WIFI_CHECK_SETTINGS ";
 private static final String WIFI_OPEN_FAILURE = "IOException: WIFI_OPEN_FALLBACK ";
 private static final String P2P_HOTSPOT_ACTIVE_FAILURE = "IOException: P2P_SYSTEM_HOTSPOT_ACTIVE ";
 private static final String P2P_CONNECTION_FAILURE = "IOException: P2P_CONNECTION_FAILED ";
 private String pendingHotspotPrompt;
 private WifiPurpose hotspotPromptPurpose, hotspotSettingsReturnPurpose;
 private WifiPurpose currentWifiPurpose = WifiPurpose.CONNECT;
 private boolean leftForHotspotSettings, disableHotspotForWifiDirect, forceSoftAp;
 private AlertDialog hotspotPrompt;
 private Button hotspotSettingsButton;
 private static final String FRAME_RATE_ACTION = "Laju bingkai";
 private Button frameRateButton;
 private AlertDialog frameRateDialog, callPlaybackDialog;
 private static final String CALL_VOLUME_ACTION = "Volume telepon";
 private Button callPlaybackButton;
 private final VideoCalibrationPanel videoCalibration = new VideoCalibrationPanel(this);
 private ProjectionTouchInput projectionTouch;
 private enum UsbBtPermissionOperation { CONNECT, CANCELLED }
 private UsbDevice pendingUsbBtDevice, authorizedUsbBtDevice;
 private String runtimeReconnectPreviousId;
 private ArrayList<String> unavailablePhonesOnReconnect;
 private String coldHandoffPeerOnReconnect;
 private long runtimeReconnectQueuedAt;
 private UsbBtPermissionOperation pendingUsbBtOperation;
 private PendingIntent usbBtPermissionIntent;
 private BroadcastReceiver usbBtPermissionReceiver;
 private boolean autoConnectArmed,autoConnectRetryUsed,bootUsbBtGrantWaiting,wirelessPrewarmScheduled;
 private long autoConnectDeadlineAt,autoConnectNotBefore,pendingUsbBtPermissionAt,lastUsbBtScanLoggedAt;
 private String autoConnectWaitReason="";
 private final Set<String> recordedAutoConnectWaits=new HashSet<String>();
 private int usbBtScanAttempt,lastUsbBtCandidateCount=-1,lastUsbBtDeviceCount=-1;
 static boolean interactionBusy(){MainActivity a=active;return a!=null&&!a.closed&&(a.startupBuilding||a.busy||a.maintenance||a.permissionPending||a.connectPending||a.connecting||UsbPermissionGate.permissionFlowActive());}
 static boolean isUsbPermissionPending(){MainActivity a=active;return a!=null&&!a.closed&&a.permissionPending;}
 final ExecutorService worker=Executors.newSingleThreadExecutor();TextView status;ProjectionSurface preview;volatile boolean closed;volatile NetworkDeadline updateRequest;boolean busy;ScrollView controls;boolean connecting;boolean projectionMode,videoReady;ConnectionProgressView connectionProgress;View videoBlank;TextView operationStatus;LinearLayout actionRow;int actionCount;StartupSplashView startupSplash;long activityStartedAt;boolean firstFrameLogged;String uiStage="CONNECT_START",probeAddress;
 VehicleCapabilityCheck vehicleCapabilityCheck;
 public void onCreate(Bundle state){
  super.onCreate(state);
  active=this;
  if (state != null) pendingHuReport = state.getString("hu_pending_report");
  startupBuilding=true;
  activityStartedAt=SystemClock.elapsedRealtime();
  setForceSoftAp(preferredHotspot());
  boolean bootAuthorized=consumeBootLaunch(getIntent());
  boolean autoLaunch=bootAuthorized||consumeUsbAttachLaunch(getIntent());
  if(autoLaunch)armBootAutoConnection(activityStartedAt);
  worker.execute(new Runnable(){public void run(){
   try{
    SharedPreferences oldPrefs=getSharedPreferences("hybrid_settings",MODE_PRIVATE);
    if(oldPrefs.contains("hotspot_ssid")||oldPrefs.contains("hotspot_passphrase")){
     oldPrefs.edit().remove("hotspot_ssid").remove("hotspot_passphrase").apply();
    }
    DiagnosticLog.prepare(MainActivity.this);
   }catch(Exception error){
    android.util.Log.w("DiPlayStartup","Diagnostic storage warmup failed",error);
   }
  }});
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  startupSplash=new StartupSplashView(this);
  setContentView(startupSplash);
  recordStartup("splash_attached");
  recordBootLaunch(bootAuthorized,autoLaunch);
  final StartupSplashView firstSplash=startupSplash;
  firstSplash.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener(){
   public boolean onPreDraw(){
    if(!splashFrameLogged){
     splashFrameLogged=true;
     recordStartup("splash_first_pre_draw");
     scheduleWirelessPrewarm();
     android.view.ViewTreeObserver tree=firstSplash.getViewTreeObserver();
     if(tree.isAlive())tree.removeOnPreDrawListener(this);
    }
    return true;
   }
  });
  uiHandler.postDelayed(new Runnable(){public void run(){
   if(!closed)buildMainContent();
  }},32);
 }
 private void scheduleWirelessPrewarm(){
  if(wirelessPrewarmScheduled)return;
  wirelessPrewarmScheduled=true;
  uiHandler.post(new Runnable(){public void run(){
   if(!closed)ConnectionPrewarm.warmWireless(getApplicationContext());
  }});
 }
 private void buildMainContent(){  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(22),dp(22),dp(22),dp(18));root.setBackgroundDrawable(panelBackground());
  LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setOrientation(0);
  ImageView logo=new ImageView(this);logo.setImageBitmap(startupSplash.logoBitmap());logo.setScaleType(ImageView.ScaleType.FIT_CENTER);LinearLayout.LayoutParams logoLp=new LinearLayout.LayoutParams(dp(50),dp(50));logoLp.rightMargin=dp(13);header.addView(logo,logoLp);
  LinearLayout brand=new LinearLayout(this);brand.setOrientation(1);TextView title=new TextView(this);title.setText("HUPLAY");title.setTextSize(25);title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));title.setTextColor(0xfff2f7fc);brand.addView(title);TextView subtitle=new TextView(this);subtitle.setText("CarPlay nirkabel • Bluetooth USB + Wi-Fi HU");subtitle.setTextSize(12);subtitle.setTextColor(0xff91a7bb);brand.addView(subtitle);header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
  TextView versionBadge=new TextView(this);String version="";try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception ignored){}versionBadge.setText(version);versionBadge.setTextSize(10);versionBadge.setTextColor(0xff9ecfe0);versionBadge.setPadding(dp(9),dp(6),dp(9),dp(6));GradientDrawable badge=new GradientDrawable();badge.setColor(0xff132638);badge.setCornerRadius(dp(20));badge.setStroke(dp(1),0xff284457);versionBadge.setBackgroundDrawable(badge);header.addView(versionBadge);root.addView(header);
  TextView section=new TextView(this);section.setText("Status koneksi");section.setTextSize(12);section.setTextColor(0xff7e9ab0);section.setPadding(0,dp(25),0,dp(8));root.addView(section);
  LinearLayout statusCard=new LinearLayout(this);statusCard.setOrientation(1);statusCard.setPadding(dp(16),dp(15),dp(16),dp(15));GradientDrawable cardBg=new GradientDrawable();cardBg.setColor(0xff111e2d);cardBg.setCornerRadius(dp(16));cardBg.setStroke(dp(1),0xff263c50);statusCard.setBackgroundDrawable(cardBg);
  LinearLayout statusLine=new LinearLayout(this);statusLine.setGravity(Gravity.CENTER_VERTICAL);View statusDot=new View(this);GradientDrawable dotBg=new GradientDrawable();dotBg.setColor(0xff38c7df);dotBg.setShape(GradientDrawable.OVAL);statusDot.setBackgroundDrawable(dotBg);LinearLayout.LayoutParams dotLp=new LinearLayout.LayoutParams(dp(9),dp(9));dotLp.rightMargin=dp(10);statusLine.addView(statusDot,dotLp);
  status=new TextView(this);status.setTextSize(16);status.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));status.setTextColor(0xffe6f0f8);status.setText("Menunggu iPhone");statusLine.addView(status);statusCard.addView(statusLine);
  boolean wifiDirect = prefersWifiDirect();
  operationStatus=new TextView(this);operationStatus.setTextSize(12);operationStatus.setTextColor(0xff91a8ba);operationStatus.setPadding(dp(19),dp(5),0,0);operationStatus.setText(wifiDirect?"Mode otomatis mengutamakan Wi-Fi Direct.":"Tekan Hubungkan, lalu pilih HUPLAY di CarPlay. Aktifkan hotspot HU untuk proyeksi.");operationStatus.setVisibility(View.VISIBLE);statusCard.addView(operationStatus);root.addView(statusCard);
   button(root,PanelAction.CONNECT,"Hubungkan",new Runnable(){public void run(){requestManualConnection();}});
  button(root,PanelAction.STOP,"Putuskan",new Runnable(){public void run(){stopConnection();}});
  hotspotSettingsButton=button(root,"Hotspot HU",new Runnable(){public void run(){showHotspotPassphraseDialog();}});
  hotspotSettingsButton.setVisibility(wifiDirect ? View.GONE : View.VISIBLE);
  button(root,"Pasangkan ulang",new Runnable(){public void run(){showSavedPairs();}});
  button(root,"Mode jaringan",new Runnable(){public void run(){showNetworkMode();}});
  button(root,PanelAction.REPORT,"Diagnostik koneksi",new Runnable(){public void run(){showHuDiagnostics();}});
  button(root,"Identitas MFi",new Runnable(){public void run(){showAccessoryIdentity();}});
  frameRateButton=button(root,FRAME_RATE_ACTION,new Runnable(){public void run(){showFrameRateDialog();}});
  button(root,"Mode musik",new Runnable(){public void run(){showMusicMode();}});
  callPlaybackButton=button(root,CALL_VOLUME_ACTION,new Runnable(){public void run(){showCallPlaybackDialog();}});
  updateFrameRateButton();
  updateCallPlaybackButton();
  TextView footer=new TextView(this);footer.setText("Tekan Kembali saat menghubungkan untuk membuka panel ini.");footer.setTextSize(11);footer.setTextColor(0xff71869b);footer.setPadding(0,dp(18),0,dp(4));root.addView(footer);
  ProjectionConfig activeProjection=WiredService.currentProjectionConfig();
  preview=new ProjectionSurface(this,activeProjection==null?ProjectionConfig.detect(this):activeProjection);
  controls=new ScrollView(this);controls.setFillViewport(true);controls.setClipToPadding(false);controls.addView(root);FrameLayout outer=new FrameLayout(this);outer.setBackgroundColor(0xff050a12);outer.addView(preview,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));videoBlank=new View(this);videoBlank.setBackgroundColor(0xff050a12);videoBlank.setClickable(false);outer.addView(videoBlank,new FrameLayout.LayoutParams(-1,-1));connectionProgress=new ConnectionProgressView(this);connectionProgress.setVisibility(View.GONE);outer.addView(connectionProgress,new FrameLayout.LayoutParams(-1,-1));
  controls.setBackgroundDrawable(panelBackground());int screenWidth=getResources().getDisplayMetrics().widthPixels;int panelWidth=Math.max(dp(1),Math.min(screenWidth,Math.min(dp(540),Math.max(dp(400),screenWidth*56/100))));outer.addView(controls,new FrameLayout.LayoutParams(panelWidth,-1,Gravity.LEFT));ViewGroup splashParent=(ViewGroup)startupSplash.getParent();if(splashParent!=null)splashParent.removeView(startupSplash);outer.addView(startupSplash,new FrameLayout.LayoutParams(-1,-1));setContentView(outer);recordStartup("content_attached");
  videoCalibration.attach(outer);
  outer.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener(){
   public boolean onPreDraw(){
    if(!firstFrameLogged){
     firstFrameLogged=true;
     recordStartup("content_first_pre_draw");
     scheduleWirelessPrewarm();
     android.view.ViewTreeObserver tree=outer.getViewTreeObserver();
     if(tree.isAlive())tree.removeOnPreDrawListener(this);
     if(startupSplash!=null&&startupSplash.getVisibility()==View.VISIBLE){
      startupSplash.animate().cancel();
      startupSplash.animate().alpha(0f).setDuration(140).withEndAction(new Runnable(){public void run(){
       if(startupSplash!=null){
        startupSplash.setVisibility(View.GONE);
        startupSplash.setClickable(false);
       }
      }});
     }
    }
    return true;
   }
  });
  registerReceiver(portStatus,new IntentFilter("local.headunit.diplay.STATUS"));portReceiverRegistered=true;
  projectionTouch=new ProjectionTouchInput();
  preview.setOnTouchListener(projectionTouch);
  preview.getHolder().addCallback(new SurfaceHolder.Callback(){
   public void surfaceCreated(SurfaceHolder holder){onProjectionSurfaceAvailable();}
   public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){onProjectionSurfaceAvailable();}
   public void surfaceDestroyed(SurfaceHolder holder){projectionTouch.setEnabled(false);WiredService.detachSurface(MainActivity.this);lifecycle("surface_destroyed");}
  });
  uiBuilt=true;startupBuilding=false;if(resumed){restoreConnection();refreshVideoBlank();lifecycle("resume");}if(connectPending)scheduleConnection(0);

 }

 private boolean isProjectionSurfaceReady(){
  return preview!=null&&preview.getHolder().getSurface().isValid();
 }
 private void onProjectionSurfaceAvailable(){
  if(closed||!resumed||!isProjectionSurfaceReady())return;
  WiredService.attachSurface(this,preview.getHolder().getSurface());
  refreshVideoBlank();
  if(connectPending)scheduleConnection(0);
 }
 private boolean waitForProjectionDialog(){
  if(resumed&&isProjectionSurfaceReady())return false;
  connectPending=true;
  recordBootWait(resumed?"surface_not_ready":"activity_background");
  // Surface creation or activity resume wakes the request. Preserve the boot deadline.
  if(resumed&&autoConnectArmed)scheduleConnection(Math.max(0,autoConnectDeadlineAt-SystemClock.elapsedRealtime()));
  return true;
 }

 private void recordStartup(final String stage){final long elapsed=Math.max(0,SystemClock.elapsedRealtime()-activityStartedAt);try{worker.execute(new Runnable(){public void run(){try{record(MainActivity.this,"APP_STARTUP",new JSONObject().put("stage",stage).put("elapsedMs",elapsed));}catch(Exception ignored){}}});}catch(RuntimeException ignored){}}
 private boolean consumeBootLaunch(Intent launch) {
  if(launch==null||!launch.getBooleanExtra("boot_launch",false)||!launch.getBooleanExtra("auto_connect",false))return false;
  SharedPreferences state=getSharedPreferences(BootAutoStartReceiver.PREFS,MODE_PRIVATE);
  String token=launch.getStringExtra("boot_launch_token");
  if(token==null||token.length()!=36||!token.equals(state.getString(BootAutoStartReceiver.LAUNCH_TOKEN_KEY,"")))return false;
  state.edit().remove(BootAutoStartReceiver.LAUNCH_TOKEN_KEY).remove(USB_ATTACH_STOPPED_KEY).apply();
  return true;
 }
 private boolean consumeUsbAttachLaunch(Intent launch) {
  if(launch==null)return false;
  String token=launch.getStringExtra("usb_attach_token");
  if(token==null||token.length()!=36)return false;
  SharedPreferences state=getSharedPreferences(BootAutoStartReceiver.PREFS,MODE_PRIVATE);
  if(state.getBoolean(USB_ATTACH_STOPPED_KEY,false)
      ||!token.equals(state.getString(USB_ATTACH_TOKEN_KEY,"")))return false;
  state.edit().remove(USB_ATTACH_TOKEN_KEY).apply();
  return true;
 }
 private void armBootAutoConnection(long now){
  clearHotspotRecovery();
  setForceSoftAp(preferredHotspot());
  connectPending=true;
  connectPendingSince=now;
  autoConnectArmed=true;
  autoConnectDeadlineAt=now+BOOT_AUTO_CONNECT_WINDOW_MS;
   autoConnectNotBefore=0;
   autoConnectRetryUsed=false;
   bootUsbBtGrantWaiting=false;
   resetBootWaitEvidence();
 }
 private void clearBootAutoConnection() {
  autoConnectArmed=false;
  autoConnectNotBefore=0;
  autoConnectRetryUsed=false;
  bootUsbBtGrantWaiting=false;
  resetBootWaitEvidence();
 }
 private void resetBootWaitEvidence(){
  autoConnectWaitReason="";
  recordedAutoConnectWaits.clear();
 }
 private void recordBootWait(String reason){
  if(!autoConnectArmed)return;
  autoConnectWaitReason=reason;
  if(recordedAutoConnectWaits.add(reason))recordAutoConnectDecision("queue_wait",reason,null,0);
 }
 private void recordAutoConnectDecision(String stage,String reason,String errorType,long retryDelayMs){
  if(!autoConnectArmed)return;
  long now=SystemClock.elapsedRealtime();
  try{
   JSONObject row=new JSONObject().put("stage",stage).put("reason",reason)
       .put("autoConnectRequested",true).put("paused",!resumed)
       .put("surfaceValid",preview!=null&&preview.getHolder().getSurface().isValid())
       .put("serviceBusy",WiredService.isBusy()).put("connectPending",connectPending)
       .put("usbPermissionPending",permissionPending)
       .put("elapsedMs",Math.max(0,now-(autoConnectDeadlineAt-BOOT_AUTO_CONNECT_WINDOW_MS)))
       .put("retryCount",autoConnectRetryUsed?1:0);
   if(errorType!=null)row.put("errorType",errorType);
   if(retryDelayMs>0)row.put("retryInMs",retryDelayMs);
   record(this,"BOOT_AUTOSTART",row);
  }catch(Exception ignored){}
 }
 private void recordBootLaunch(final boolean bootLaunch,final boolean autoConnect){
  final long capturedAt=SystemClock.elapsedRealtime();
  final long activityElapsed=Math.max(0,capturedAt-activityStartedAt);
  final boolean isConnecting=connecting;
  final boolean isConnectPending=connectPending;
  final boolean isUsbPermissionPending=permissionPending;
  // A durable boot record must not hold up the Wi-Fi settings and manual connection worker.
  try{AsyncTask.THREAD_POOL_EXECUTOR.execute(new Runnable(){public void run(){
   try{
    SharedPreferences state=getSharedPreferences(BootAutoStartReceiver.PREFS,MODE_PRIVATE);
    long recordedAt=state.getLong("elapsedMs",-1);
    long receiverAge=recordedAt>=0?capturedAt-recordedAt:-1;
    boolean withinWindow=receiverAge>=0&&receiverAge<=86400000L;
    String origin=bootLaunch?"boot_receiver":autoConnect?"usb_attach":"ordinary_activity";
    JSONObject row=new JSONObject().put("stage","activity_entry").put("origin",origin)
        .put("bootLaunch",bootLaunch).put("autoConnectRequested",autoConnect)
        .put("receiverAttempted",withinWindow).put("connecting",isConnecting)
        .put("connectPending",isConnectPending).put("usbPermissionPending",isUsbPermissionPending)
        .put("sdk",Build.VERSION.SDK_INT).put("elapsedMs",activityElapsed);
    if(withinWindow){
     String stage=state.getString("stage","unknown");
     String error=state.getString("errorType","");
     row.put("receiverStage",stage.matches("[A-Za-z0-9_]{1,48}")?stage:"unknown")
         .put("receiverAgeMs",receiverAge);
     if(error.matches("[A-Za-z0-9_]{1,48}"))row.put("receiverErrorType",error);
    }
    DiagnosticLog.recordImmediately(MainActivity.this,"BOOT_AUTOSTART",row);
    if(receiverAge>=0&&state.getLong("elapsedMs",-1)==recordedAt
        &&state.getString(BootAutoStartReceiver.LAUNCH_TOKEN_KEY,"").isEmpty()){
     state.edit().remove("stage").remove("errorType").remove("elapsedMs").apply();
    }
   }catch(Exception ignored){}
  }});}catch(RuntimeException ignored){}
 }

 int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}

 private static final String PREF_HU_HOTSPOT = "hu_hotspot_preferred";
 private static final int SAVE_HU_DIAGNOSTICS = 715;
 private String pendingHuReport;

 private boolean preferredHotspot() {
  boolean knownHu = "ac8227l".equalsIgnoreCase(Build.HARDWARE) && Build.VERSION.SDK_INT == 23;
  return getSharedPreferences("hybrid_settings", MODE_PRIVATE).getBoolean(PREF_HU_HOTSPOT, knownHu);
 }

 private AlertDialog wirelessPairingDialog;

 static void confirmWirelessPairing(String attempt, int code,
         kotlin.jvm.functions.Function1<? super Boolean, kotlin.Unit> answer) {
  final MainActivity activity = active;
  if (activity == null) {
   answer.invoke(false);
   return;
  }
  final long deadline = SystemClock.elapsedRealtime() + 28_000L;
  activity.uiHandler.post(new Runnable() {
   @Override public void run() { activity.showWirelessPairing(attempt, code, deadline, answer); }
  });
 }

 private boolean canConfirmPairing(String attempt, long deadline) {
  return active == this && resumed && !closed && !isFinishing()
      && SystemClock.elapsedRealtime() < deadline
      && attempt.equals(connectionId) && attempt.equals(WiredService.currentConnectionId());
 }

 private void showWirelessPairing(String attempt, int code, long deadline,
         kotlin.jvm.functions.Function1<? super Boolean, kotlin.Unit> answer) {
  if (!canConfirmPairing(attempt, deadline)) {
   answer.invoke(false);
   return;
  }
  dismissWirelessPairing();
  final java.util.concurrent.atomic.AtomicBoolean answered = new java.util.concurrent.atomic.AtomicBoolean();
  AlertDialog prompt = new AlertDialog.Builder(this)
      .setTitle("Cocokkan kode dengan iPhone")
      .setMessage(String.format(Locale.US, "%06d", code))
      .setPositiveButton("Kode sama", new DialogInterface.OnClickListener() {
       @Override public void onClick(DialogInterface dialog, int which) {
        if (answered.compareAndSet(false, true)) answer.invoke(canConfirmPairing(attempt, deadline));
       }
      })
      .setNegativeButton("Tolak", null).create();
  prompt.setOnDismissListener(new DialogInterface.OnDismissListener() {
   @Override public void onDismiss(DialogInterface dialog) {
    if (answered.compareAndSet(false, true)) answer.invoke(false);
    if (wirelessPairingDialog == prompt) wirelessPairingDialog = null;
   }
  });
  wirelessPairingDialog = prompt;
  prompt.show();
  uiHandler.postDelayed(new Runnable() {
   @Override public void run() {
    if (wirelessPairingDialog == prompt) prompt.dismiss();
   }
  }, Math.max(0L, deadline - SystemClock.elapsedRealtime()));
 }

 private void dismissWirelessPairing() {
  if (wirelessPairingDialog != null) wirelessPairingDialog.dismiss();
 }

 private void showNetworkMode() {
  if (interactionBusy() || WiredService.isBusy()) {
   showOperation("Putuskan koneksi sebelum mengubah mode jaringan.");
   return;
  }
  String[] modes = {"Hotspot HU", "Otomatis • utamakan Wi-Fi Direct"};
  new AlertDialog.Builder(this).setTitle("Mode jaringan")
      .setSingleChoiceItems(modes, preferredHotspot() ? 0 : 1, new DialogInterface.OnClickListener() {
       @Override public void onClick(DialogInterface dialog, int choice) {
        boolean hotspot = choice == 0;
        getSharedPreferences("hybrid_settings", MODE_PRIVATE).edit().putBoolean(PREF_HU_HOTSPOT, hotspot).apply();
        setForceSoftAp(hotspot);
        showOperation(hotspot ? "Aktifkan hotspot HU dan sambungkan iPhone ke jaringan itu."
                             : "HUPLAY akan mengutamakan Wi-Fi Direct.");
        dialog.dismiss();
       }
      })
      .setNegativeButton("Tutup", null).show();
 }

 private void showSavedPairs() {
  if (interactionBusy() || WiredService.isBusy()) {
   showOperation("Tunggu sampai koneksi berhenti sebelum memasangkan ulang.");
   return;
  }
  final List<LinkKeyStore.SavedPair> pairs = LinkKeyStore.savedPairs(this);
  if (pairs.isEmpty()) {
   new AlertDialog.Builder(this).setTitle("Belum ada pasangan di aplikasi ini")
       .setMessage("Jika pernah terhubung, lupakan HUPLAY di menu Bluetooth dan CarPlay pada iPhone. Setelah itu tekan Hubungkan dan pilih HUPLAY di CarPlay.")
       .setPositiveButton("Tutup", null).show();
   return;
  }
  String[] labels = new String[pairs.size()];
  for (int i = 0; i < labels.length; i++) labels[i] = pairs.get(i).label();
  new AlertDialog.Builder(this).setTitle("Pilih pasangan Bluetooth")
      .setItems(labels, new DialogInterface.OnClickListener() {
       public void onClick(DialogInterface dialog, int which) { confirmForget(pairs.get(which)); }
      })
      .setNegativeButton("Batal", null).show();
 }

 private void confirmForget(final LinkKeyStore.SavedPair pair) {
  new AlertDialog.Builder(this).setTitle("Lupakan pasangan ini?")
      .setMessage(pair.label() + "\n\nHanya pasangan Bluetooth ini yang dihapus dari HUPLAY. Lupakan juga HUPLAY di Bluetooth dan CarPlay iPhone.")
      .setPositiveButton("Lupakan", new DialogInterface.OnClickListener() {
       public void onClick(DialogInterface dialog, int which) {
       if (interactionBusy() || WiredService.isBusy()) {
        showOperation("Putuskan koneksi terlebih dahulu.");
        return;
       }
       pair.forget(MainActivity.this);
       showOperation("Pasangan dihapus. Lupakan HUPLAY di iPhone lalu tekan Hubungkan.");
       }
      }).setNegativeButton("Batal", null).show();
 }

 private void showMusicMode(){
  final android.content.SharedPreferences prefs=getSharedPreferences("hybrid_settings",MODE_PRIVATE);
  String[] modes={"Real-time • AAC atau PCM","PCM saja • jika musik berhenti","Otomatis • seperti hu.7"};
  new AlertDialog.Builder(this).setTitle("Mode musik HUPLAY")
   .setSingleChoiceItems(modes,prefs.getInt("hu_music_mode",0),new DialogInterface.OnClickListener(){
    public void onClick(DialogInterface dialog,int which){
     prefs.edit().putInt("hu_music_mode",which).apply();
     dialog.dismiss();
     showOperation("Mode musik disimpan. Putuskan dan hubungkan kembali CarPlay untuk menerapkan.");
    }
   }).setNegativeButton("Tutup",null).show();
 }
 private void showAccessoryIdentity() {
  if (interactionBusy() || WiredService.isBusy()) {
   showOperation("Putuskan koneksi sebelum mengatur identitas aksesori.");
   return;
  }
  boolean selected = VerifiedMfiCache.selected(this);
  AlertDialog.Builder dialog = new AlertDialog.Builder(this).setTitle("Identitas aksesori MFi")
      .setMessage((selected ? "Identitas sistem sudah dipilih." : "Aplikasi akan memakai identitas MFi bawaan.")
       + "\n\nAPK pribadi ini berisi kunci MFi. Jangan bagikan APK. Jika Anda memilih sertifikat Android, aplikasi akan memakainya sampai pilihan dilepas.")
      .setNegativeButton("Tutup", null)
      .setPositiveButton("Pilih sertifikat", new DialogInterface.OnClickListener() {
       public void onClick(DialogInterface dialog, int which) { chooseAccessoryIdentity(); }
      });
  if (selected) dialog.setNeutralButton("Lepas pilihan", new DialogInterface.OnClickListener() {
   public void onClick(DialogInterface dialog, int which) {
    if (interactionBusy() || WiredService.isBusy()) return;
    VerifiedMfiCache.clearSelection(MainActivity.this);
    showOperation("Pilihan dilepas. Sertifikat tetap di Android.");
   }
  });
  dialog.show();
 }

 private void chooseAccessoryIdentity() {
  if (interactionBusy() || WiredService.isBusy()) return;
  try {
   android.security.KeyChain.choosePrivateKeyAlias(this, new android.security.KeyChainAliasCallback() {
    public void alias(final String alias) {
     runOnUiThread(new Runnable() {
      public void run() {
       if (closed || isFinishing() || alias == null || interactionBusy() || WiredService.isBusy()) return;
       task("accessory", new Work() {
        public String run() {
         try {
          VerifiedMfiCache.select(getApplicationContext(), alias);
          return "Identitas dipilih. iPhone akan memverifikasinya saat tersambung.";
         } catch (Exception invalid) {
          return "Identitas tidak dapat dipakai. Periksa sertifikat aksesori dan izin di HU.";
         }
        }
       });
      }
     });
    }
   }, new String[]{"EC"}, null, null, -1, null);
  } catch (RuntimeException unavailable) {
   showOperation("Pemilih kredensial Android tidak tersedia di HU ini.");
  }
 }

 private void showHuDiagnostics() {
  worker.execute(new Runnable() {
   @Override public void run() {
    try {
     final String report = HuConnectionReport.collect(getApplicationContext());
     runOnUiThread(new Runnable() {
      @Override public void run() { displayHuDiagnostics(report); }
     });
    } catch (Exception error) {
     postHuStatus("Gagal membaca log koneksi.");
    }
   }
  });
 }

 private void displayHuDiagnostics(final String report) {
  if (closed || isFinishing()) return;
  TextView text = new TextView(this);
  text.setText(report);
  text.setTextIsSelectable(true);
  text.setPadding(dp(20), dp(12), dp(20), dp(12));
  ScrollView view = new ScrollView(this);
  view.addView(text);
  AlertDialog.Builder dialog = new AlertDialog.Builder(this).setTitle("Diagnostik koneksi")
      .setView(view).setNegativeButton("Tutup", null)
      .setNeutralButton("Salin", new DialogInterface.OnClickListener() {
       @Override public void onClick(DialogInterface d, int which) { copyHuReport(report); }
      });
  if (Build.VERSION.SDK_INT >= 19) {
   dialog.setPositiveButton("Simpan log", new DialogInterface.OnClickListener() {
    @Override public void onClick(DialogInterface d, int which) { exportHuReport(report); }
   });
  }
  dialog.show();
 }

 private void postHuStatus(final String message) {
  runOnUiThread(new Runnable() {
   @Override public void run() { showOperation(message); }
  });
 }

 private void copyHuReport(String report) {
  android.content.ClipboardManager clipboard =
      (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
  if (clipboard == null) {
   showOperation("Papan klip tidak tersedia.");
   return;
  }
  clipboard.setPrimaryClip(ClipData.newPlainText("HUPLAY", report));
  showOperation("Log koneksi disalin.");
 }

 private void exportHuReport(String report) {
  pendingHuReport = report;
  try {
   Intent save = new Intent("android.intent.action.CREATE_DOCUMENT").addCategory(Intent.CATEGORY_OPENABLE)
       .setType("text/plain").putExtra(Intent.EXTRA_TITLE, "HUPLAY.txt");
   startActivityForResult(save, SAVE_HU_DIAGNOSTICS);
  } catch (ActivityNotFoundException missing) {
   pendingHuReport = null;
   copyHuReport(report);
  }
 }

 private boolean prefersWifiDirect() {
  return !forceSoftAp && LegacyCarHotspot.usesWifiDirect(this);
 }

 private void setForceSoftAp(boolean force) {
  if (forceSoftAp == force) return;
  forceSoftAp = force;
  if (hotspotSettingsButton != null) {
   hotspotSettingsButton.setVisibility(prefersWifiDirect() ? View.GONE : View.VISIBLE);
  }
 }

 private void showHotspotPassphraseDialog() {
  if (busy || maintenance || closed) return;
  if (connecting || connectPending || permissionPending || WiredService.isBusy()) {
   showOperation("Putuskan koneksi sebelum mengubah pengaturan hotspot HU.");
   return;
  }
  if (!LegacyCarHotspot.isSupported(this)) {
   checkWifiSetup(WifiPurpose.SETTINGS);
   return;
  }
  LinearLayout options = new LinearLayout(this);
  options.setOrientation(LinearLayout.VERTICAL);
  options.setPadding(dp(20), 0, dp(20), 0);
  CheckBox autoStart = new CheckBox(this);
  autoStart.setText("Aktifkan hotspot otomatis saat menghubungkan");
  autoStart.setChecked(LegacyCarHotspot.isAutoStartEnabled(this));
  autoStart.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
   public void onCheckedChanged(CompoundButton button, boolean checked) {
    LegacyCarHotspot.setAutoStartEnabled(MainActivity.this, checked);
    showOperation(checked ? "Hotspot HU akan aktif otomatis pada koneksi berikutnya." : "Aktifkan hotspot HU sebelum menghubungkan.");
   }
  });
  options.addView(autoStart);
  CheckBox mobileDataOff = new CheckBox(this);
  mobileDataOff.setText("Matikan data seluler HU sebelum menghubungkan");
  mobileDataOff.setChecked(LegacyCarHotspot.isMobileDataIsolationEnabled(this));
  mobileDataOff.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
   public void onCheckedChanged(CompoundButton button, boolean checked) {
    LegacyCarHotspot.setMobileDataIsolationEnabled(MainActivity.this, checked);
   }
  });
  options.addView(mobileDataOff);
  Button mobileDataSettings = new Button(this);
  mobileDataSettings.setText("Pengaturan data seluler HU");
  options.addView(mobileDataSettings);
  final AlertDialog hotspotSettings = new AlertDialog.Builder(this)
      .setTitle("Pengaturan Wi-Fi HU")
      .setMessage("Jika hotspot sering terputus, coba matikan data seluler HU. HU akan kehilangan akses internet seluler. Aktifkan lagi setelah pengujian.")
      .setView(options)
      .setPositiveButton("Selesai", null)
      .setNeutralButton("Kata sandi", new DialogInterface.OnClickListener() {
       public void onClick(DialogInterface ignored, int which) { checkWifiSetup(WifiPurpose.SETTINGS); }
      })
      .setNegativeButton("Atur hotspot", new DialogInterface.OnClickListener() {
       public void onClick(DialogInterface ignored, int which) { openSystemHotspotSettings(); }
      }).show();
  mobileDataSettings.setOnClickListener(new View.OnClickListener() {
   public void onClick(View view) {
    hotspotSettings.dismiss();
    openVehicleMobileDataSettings();
   }
  });
 }

 private void openVehicleMobileDataSettings() {
  if (closed || busy || maintenance) return;
  if (connecting || connectPending || permissionPending || WiredService.isBusy()) {
   showOperation("Putuskan koneksi sebelum mengatur data seluler HU.");
   return;
  }
  showOperation("Untuk mengecek kestabilan hotspot, matikan data seluler HU dan biarkan data seluler iPhone aktif. Aktifkan lagi di sini jika HU memerlukan internet.");
  try {
   startActivity(new Intent(Intent.ACTION_MAIN)
       .setClassName("com.android.settings", "com.android.settings.Settings$DataUsageSummaryActivity"));
  } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
   try {
    startActivity(new Intent(android.provider.Settings.ACTION_DATA_ROAMING_SETTINGS));
   } catch (android.content.ActivityNotFoundException | SecurityException noMobileSettings) {
    showOperation("Atur data seluler di menu Penggunaan data atau Jaringan seluler pada HU.");
   }
  }
 }

 private void checkWifiSetup(WifiPurpose purpose) { checkWifiSetup(purpose, false); }

 private void checkWifiSetup(final WifiPurpose purpose, final boolean afterOpeningSettings) {
  final boolean connectAfter = purpose.connecting();
  if (busy || maintenance || closed) return;
  if (!connectAfter && (connectPending || permissionPending)) {
   showOperation("HUPLAY sedang menyiapkan koneksi. Tekan Putuskan untuk mengubah kata sandi hotspot HU.");
   return;
  }
  if (connectAfter) {
   // Manual connection now owns the flow, even if the boot queue was waiting for USB.
   clearHotspotRecovery();
   recordAutoConnectDecision("queue_cancelled","manual_connect",null,0);
   clearBootAutoConnection();
   clearRuntimeReconnect();
   requestStartedAt = 0;
   connectPending = false;
   connectPendingSince = 0;
   uiHandler.removeCallbacks(tryConnection);
  }
  if (prefersWifiDirect()) {
   if (connectAfter) enqueueManualConnection();
   return;
  }
  final int request = ++wifiSetupRequest;
  busy = true;
  showOperation("Memeriksa hotspot HU…");
  try {
   worker.execute(new Runnable() { public void run() {
    HybridWifiSetup found = null;
    String failureReason = null;
    final boolean requireStarted = afterOpeningSettings
        || (connectAfter && !LegacyCarHotspot.isAutoStartEnabled(MainActivity.this));
    final long checkUntil = SystemClock.elapsedRealtime() + (afterOpeningSettings ? 2500L : 0L);
    do {
     try {
      found = requireStarted ? HybridNetwork.requireWifiSetup(MainActivity.this)
          : HybridNetwork.readConfiguredWifiSetup(MainActivity.this);
      break;
     } catch (HybridHotspotException unavailable) {
      failureReason = unavailable.getReason();
     } catch (RuntimeException unavailable) {
      failureReason = "ap_config_unavailable";
     }
     if (!afterOpeningSettings || !"ap_not_enabled".equals(failureReason)
         || closed || SystemClock.elapsedRealtime() >= checkUntil) break;
     // The user may return while Android is still bringing the hotspot up.
     SystemClock.sleep(250L);
    } while (!closed);
    final HybridWifiSetup setup = found;
    final String reason = failureReason;
    if (setup == null) {
     try { record(MainActivity.this,"HU_WIFI_SETUP",new JSONObject().put("reason",reason)); }
     catch (Exception ignored) { }
    }
    runOnUiThread(new Runnable() { public void run() {
     busy = false;
     if (closed || isFinishing() || request != wifiSetupRequest || connecting) return;
     if (setup == null && afterOpeningSettings && "ap_not_enabled".equals(reason)) {
      showOperation("Hotspot HU belum aktif. Aktifkan hotspot lalu tekan Hubungkan.");
     } else if (setup == null) {
      showHotspotNotReady(reason, connectAfter ? purpose : null);
     } else if (resumed && (!afterOpeningSettings || hasWindowFocus())) {
      useWifiSetup(setup, purpose);
     } else if (afterOpeningSettings) {
      // Defer one continuation if the OEM has put a system screen over DiPlay.
      hotspotSettingsReturnPurpose = purpose;
      leftForHotspotSettings = true;
     }
    }});
   }});
  } catch (RejectedExecutionException rejected) {
   busy = false;
   showOperation("Hotspot HU belum bisa diperiksa. Coba lagi.");
  }
 }

 private void showHotspotNotReady(String reason, WifiPurpose purpose) {
  String detail;
  if ("ap_security_unsupported".equals(reason)) {
   detail = "Pilih WPA2-PSK di pengaturan hotspot HU, simpan lalu coba lagi.";
  } else if ("ap_ssid_invalid".equals(reason)) {
   detail = "Masukkan nama hotspot yang valid dengan panjang maksimal 32 byte UTF-8, simpan lalu coba lagi.";
  } else if ("ap_not_enabled".equals(reason)) {
   detail = "Aktifkan hotspot Wi-Fi di pengaturan HU.";
  } else {
   detail = "HUPLAY belum bisa membaca konfigurasi hotspot. Periksa pengaturan hotspot HU, simpan lalu coba lagi.";
  }
  queueHotspotPrompt(detail, purpose, false);
 }

 private void queueHotspotPrompt(String detail, WifiPurpose purpose, boolean disableHotspot) {
  pendingHotspotPrompt = detail;
  hotspotPromptPurpose = purpose;
  disableHotspotForWifiDirect = disableHotspot;
  showOperation(detail);
  continueHotspotRecovery();
 }

 private void clearHotspotRecovery() {
  pendingHotspotPrompt = null;
  hotspotPromptPurpose = null;
  hotspotSettingsReturnPurpose = null;
  leftForHotspotSettings = false;
  disableHotspotForWifiDirect = false;
  if (hotspotPrompt != null) hotspotPrompt.dismiss();
 }

 private void continueHotspotRecovery() {
  if (active != this || closed || !resumed || !hasWindowFocus() || isFinishing()
      || !uiBuilt || busy || maintenance || connecting || connectPending || permissionPending || videoReady) return;
  if (hotspotSettingsReturnPurpose != null && leftForHotspotSettings) {
   WifiPurpose purpose = hotspotSettingsReturnPurpose;
   clearHotspotRecovery();
   checkWifiSetup(purpose, true);
   return;
  }
  if (pendingHotspotPrompt == null || hotspotPrompt != null) return;
  final WifiPurpose purpose = hotspotPromptPurpose;
  final boolean disableHotspot = disableHotspotForWifiDirect;
  final AlertDialog dialog = new AlertDialog.Builder(this)
      .setTitle(disableHotspot ? "Matikan hotspot HU" : "Hotspot HU belum siap")
      .setMessage(pendingHotspotPrompt + (purpose == null ? "" : "\nKembali ke HUPLAY setelah mengatur hotspot untuk melanjutkan koneksi."))
      .setPositiveButton("Atur hotspot", new DialogInterface.OnClickListener() {
       public void onClick(DialogInterface ignored, int which) {
        clearHotspotRecovery();
        openSystemHotspotSettings(purpose, disableHotspot);
       }
      })
      .setNegativeButton("Batal", new DialogInterface.OnClickListener() {
       public void onClick(DialogInterface ignored, int which) { clearHotspotRecovery(); }
      }).create();
  dialog.setOnCancelListener(new DialogInterface.OnCancelListener() {
   public void onCancel(DialogInterface ignored) { clearHotspotRecovery(); }
  });
  dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
   public void onDismiss(DialogInterface ignored) { if (hotspotPrompt == dialog) hotspotPrompt = null; }
  });
  hotspotPrompt = dialog;
  try {
   dialog.show();
  } catch (WindowManager.BadTokenException unavailable) {
   hotspotPrompt = null;
  }
 }

 private void openSystemHotspotSettings() { openSystemHotspotSettings(null, false); }

 private void openSystemHotspotSettings(WifiPurpose resumePurpose, boolean disableHotspot) {
  hotspotSettingsReturnPurpose = resumePurpose;
  leftForHotspotSettings = false;
  try {
   startActivity(new Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"));
  } catch (RuntimeException unavailable) {
   try {
    startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));
   } catch (RuntimeException noSettings) {
    hotspotSettingsReturnPurpose = null;
    showOperation(disableHotspot ? "Matikan hotspot di pengaturan HU." : "Aktifkan hotspot Wi-Fi di pengaturan HU.");
    return;
   }
  }
  showOperation(disableHotspot ? "Matikan hotspot HU, kembali ke HUPLAY lalu tekan Hubungkan."
      : resumePurpose == null ? "Aktifkan hotspot HU, kembali ke HUPLAY lalu tekan Hubungkan."
      : "Aktifkan hotspot HU lalu kembali ke HUPLAY untuk melanjutkan koneksi.");
 }


 private void useWifiSetup(final HybridWifiSetup setup, final WifiPurpose purpose) {
  boolean connectAfter = purpose.connecting();
  HybridWifiCredential credential = setup.getCredential();
  String source = credential.getSource();
  boolean systemProvidesCredential = "android_softap_configuration".equals(source)
      || "android_softap_configuration_open".equals(source);
  if (connectAfter && credential.getAvailable() && !canReviewWifi) {
   connectWithWifiSetup(setup, purpose);
   return;
  }
  if (systemProvidesCredential) {
   boolean open = "android_softap_configuration_open".equals(source);
   String detail = open ? "Hotspot ini tidak memakai kata sandi." : "HUPLAY memakai kata sandi hotspot yang tersimpan di HU. Anda dapat mengubahnya di pengaturan hotspot.";
   AlertDialog.Builder dialog = new AlertDialog.Builder(this)
       .setTitle(connectAfter ? "Periksa hotspot HU" : "Hotspot HU saat ini")
       .setMessage("Hotspot HU “" + setup.getSsid() + "”. " + detail
           + (connectAfter ? " Sambungkan iPhone ke hotspot ini melalui menu Wi-Fi lalu coba lagi." : ""))
       .setNegativeButton(connectAfter ? "Batal" : "Tutup", null);
   DialogInterface.OnClickListener settings = new DialogInterface.OnClickListener() {
    public void onClick(DialogInterface ignored, int which) { openSystemHotspotSettings(); }
   };
   if (connectAfter) {
    dialog.setPositiveButton("Coba lagi", new DialogInterface.OnClickListener() {
     public void onClick(DialogInterface ignored, int which) { connectWithWifiSetup(setup, purpose); }
    }).setNeutralButton("Atur hotspot", settings);
   } else {
    dialog.setPositiveButton("Atur hotspot", settings);
   }
   showOperation(detail);
   dialog.show();
   return;
  }
  showWifiPassphraseEditor(setup, purpose);
 }

 private void connectWithWifiSetup(HybridWifiSetup setup, WifiPurpose purpose) {
  if (HybridNetwork.isCurrentWifiSetup(this, setup)) {
   enqueueManualConnection();
  } else {
   wifiSetupChanged(purpose);
  }
 }

 private void wifiSetupChanged(WifiPurpose purpose) {
  Toast.makeText(this, "Pengaturan hotspot HU berubah. Periksa kembali.", Toast.LENGTH_SHORT).show();
  checkWifiSetup(purpose);
 }

 private void showWifiPassphraseEditor(final HybridWifiSetup setup, final WifiPurpose purpose) {
  final boolean connectAfter = purpose.connecting();
  final boolean haveSaved = setup.getHasSavedPassphrase();
  final EditText input = new EditText(this);
  input.setSingleLine(true);
  input.setSaveEnabled(false);
  input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
  input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
  input.setHint(haveSaved ? "Kata sandi baru" : "Kata sandi hotspot HU");

  CheckBox reveal = new CheckBox(this);
  reveal.setText("Tampilkan kata sandi");
  reveal.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
   public void onCheckedChanged(CompoundButton button, boolean checked) {
    input.setTransformationMethod(checked ? null : android.text.method.PasswordTransformationMethod.getInstance());
    input.setSelection(input.length());
   }
  });
  LinearLayout inputBox = new LinearLayout(this);
  inputBox.setOrientation(LinearLayout.VERTICAL);
  inputBox.setPadding(dp(24), dp(8), dp(24), 0);
  inputBox.addView(input, new LinearLayout.LayoutParams(-1, -2));
  inputBox.addView(reveal, new LinearLayout.LayoutParams(-1, -2));

  String detail = haveSaved
      ? "Kata sandi hotspot ini sudah tersimpan. Perbarui di sini jika kata sandi berubah."
      : "HU tidak menyediakan kata sandi. Masukkan kata sandi hotspot HU agar CarPlay dapat mengirimkannya ke iPhone yang dipasangkan.";
  showOperation(detail);
  AlertDialog.Builder builder = new AlertDialog.Builder(this)
      .setTitle(connectAfter ? "Kata sandi hotspot CarPlay" : "Atur kata sandi hotspot HU")
      .setMessage("Hotspot HU “" + setup.getSsid() + "”.\n" + detail)
      .setView(inputBox)
      .setPositiveButton(connectAfter ? "Simpan dan hubungkan" : "Simpan", null)
      .setNegativeButton("Batal", null);
  if (connectAfter && haveSaved) {
   builder.setNeutralButton("Pakai yang tersimpan",
       new DialogInterface.OnClickListener() {
        public void onClick(DialogInterface ignored, int which) { connectWithWifiSetup(setup, purpose); }
       });
  } else if (haveSaved) {
   builder.setNeutralButton("Hapus kata sandi", new DialogInterface.OnClickListener() {
    public void onClick(DialogInterface ignored, int which) {
     if (HybridNetwork.clearHotspotPassphrase(MainActivity.this, setup)) {
      showOperation("HUPLAY telah menghapus kata sandi hotspot yang tersimpan.");
     } else {
      wifiSetupChanged(WifiPurpose.SETTINGS);
     }
    }
   });
  }
  final AlertDialog dialog = builder.create();
  dialog.show();
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
   public void onClick(View view) {
    String passphrase = input.getText().toString();
    if (!HybridNetwork.isHotspotPassphrase(passphrase)) {
     input.setError("Gunakan 8–63 karakter ASCII yang dapat dicetak.");
     return;
    }
    dialog.dismiss();
    if (!HybridNetwork.saveHotspotPassphrase(MainActivity.this, setup, passphrase)) {
     wifiSetupChanged(purpose);
     return;
    }
    canReviewWifi = false;
    if (connectAfter) {
     enqueueManualConnection();
    } else {
     showOperation("Kata sandi hotspot HU tersimpan.");
    }
   }
  });
 }

 void updateFrameRateButton() {
  frameRateButton.setText(FRAME_RATE_ACTION + " " + PlaybackOptions.read(this) + " FPS");
 }

 private void updateCallPlaybackButton() {
  int saved = CallVolumeOptions.read(this);
  callPlaybackButton.setText(CALL_VOLUME_ACTION + " · " + CallVolumeOptions.format(saved));
 }

 private void showCallPlaybackDialog() {
  LinearLayout content = new LinearLayout(this);
  content.setOrientation(LinearLayout.VERTICAL);
  content.setPadding(dp(24), dp(8), dp(24), dp(4));

  TextView explanation = new TextView(this);
  explanation.setText("Pengaturan ini hanya mengubah volume suara panggilan CarPlay. Pada 0 dB, volume mengikuti volume media HU.");
  content.addView(explanation);

  final TextView value = new TextView(this);
  value.setGravity(Gravity.CENTER_HORIZONTAL);
  value.setTextSize(22);
  value.setPadding(0, dp(14), 0, dp(4));
  content.addView(value);

  final SeekBar slider = new SeekBar(this);
  slider.setMax(CallDownlinkGain.MAX_DB - CallDownlinkGain.MIN_DB);
  int saved = CallVolumeOptions.read(this);
  slider.setProgress(saved - CallDownlinkGain.MIN_DB);
  slider.setContentDescription(CALL_VOLUME_ACTION);
  value.setText(CallVolumeOptions.format(saved));
  slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
   public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
    value.setText(CallVolumeOptions.format(CallDownlinkGain.MIN_DB + progress));
   }
   public void onStartTrackingTouch(SeekBar bar) {}
   public void onStopTrackingTouch(SeekBar bar) {}
  });
  content.addView(slider);

  callPlaybackDialog = new AlertDialog.Builder(this)
      .setTitle(CALL_VOLUME_ACTION)
      .setView(content)
      .setNegativeButton("Batal", null)
      .setNeutralButton("Atur ke 0 dB", null)
      .setPositiveButton("Simpan", new DialogInterface.OnClickListener() {
       public void onClick(DialogInterface dialog, int which) {
        if (closed) return;
        int selected = CallDownlinkGain.MIN_DB + slider.getProgress();
        CallVolumeOptions.save(MainActivity.this, selected);
        updateCallPlaybackButton();
        showOperation(CALL_VOLUME_ACTION + " diatur ke " + CallVolumeOptions.format(selected) + ".");
       }
      }).create();
  maintenance = true;
  callPlaybackDialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
   public void onDismiss(DialogInterface dialog) {
    callPlaybackDialog = null;
    maintenance = false;
    if (!closed && connectPending) scheduleConnection(0);
   }
  });
  callPlaybackDialog.show();
  callPlaybackDialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() {
   public void onClick(View view) { slider.setProgress(CallDownlinkGain.DEFAULT_DB - CallDownlinkGain.MIN_DB); }
  });
 }

 private void showFrameRateDialog() {
  final int[] rates = PlaybackOptions.rates();
  final int current = PlaybackOptions.read(this);
  final CharSequence[] labels = new CharSequence[rates.length];
  for (int index = 0; index < rates.length; index++) {
   int fps = rates[index];
   String description;
   switch (fps) {
    case 15: description = "Beban ringan"; break;
    case 20: description = "Seimbang"; break;
    case 30: description = "Gerakan lebih mulus"; break;
    default: description = "FPS tinggi eksperimental";
   }
   labels[index] = fps + " FPS · " + description;
  }
  final boolean[] compare = {false};
  frameRateDialog = new AlertDialog.Builder(this)
      .setTitle("Laju bingkai untuk koneksi berikutnya")
      .setSingleChoiceItems(labels, Arrays.binarySearch(rates, current), null)
      .setNegativeButton("Batal", null)
      .setNeutralButton("Bandingkan", new DialogInterface.OnClickListener() {
       public void onClick(DialogInterface dialog, int which) { compare[0] = true; }
      })
      .setPositiveButton("Simpan", new DialogInterface.OnClickListener() {
       public void onClick(DialogInterface dialog, int which) {
        int index = ((AlertDialog) dialog).getListView().getCheckedItemPosition();
        if (closed || index < 0 || index >= rates.length) return;
        int fps = rates[index];
        PlaybackOptions.save(MainActivity.this, fps);
        updateFrameRateButton();
        showOperation("Pilihan " + fps + " FPS tersimpan. " + (connecting ? "Putuskan lalu hubungkan kembali untuk menerapkannya." : "Pengaturan berlaku pada koneksi berikutnya."));
       }
      }).create();
  maintenance = true;
  frameRateDialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
   public void onDismiss(DialogInterface dialog) {
    frameRateDialog = null;
    maintenance = false;
    if (!closed && connectPending) scheduleConnection(0);
    if (compare[0]) showVideoCalibrationIntro();
   }
  });
  frameRateDialog.show();
 }

 private void showVideoCalibrationIntro() {
  if (closed || !resumed || busy || maintenance || videoCalibration.isActive()) return;
  if (!WiredService.isVideoReady() || !videoReady) {
   showOperation("Tunggu hingga layar CarPlay muncul, lalu buka Laju bingkai untuk membandingkan pengaturan.");
   return;
  }
  new AlertDialog.Builder(this)
      .setTitle("Bandingkan kelancaran gambar")
      .setMessage("Parkirkan kendaraan sebelum memilih kelompok.\nStandar • " + VideoCalibrationPanel.Group.BASIC.describeRates()
          + "\nFPS tinggi • " + VideoCalibrationPanel.Group.HIGH.describeRates()
          + ". Pengaturan 40 FPS ke atas masih eksperimental.\n\nHUPLAY akan mengubah FPS otomatis. Buka daftar yang sama tiap putaran dan gulir selama 15 detik sesuai petunjuk. Tekan Kembali untuk membatalkan.")
      .setNegativeButton("Batal", null)
      .setNeutralButton("FPS tinggi", new DialogInterface.OnClickListener() {
       public void onClick(DialogInterface dialog, int which) { videoCalibration.start(VideoCalibrationPanel.Group.HIGH); }
      })
      .setPositiveButton("Standar", new DialogInterface.OnClickListener() {
       public void onClick(DialogInterface dialog, int which) { videoCalibration.start(VideoCalibrationPanel.Group.BASIC); }
      }).show();
 }

 Drawable panelBackground(){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xf5121f30,0xf60b1421,0xf6080e18});d.setStroke(dp(1),0x222f5368);return d;}
 private enum PanelAction { CONNECT, STOP, REPORT, SETTING }
 Drawable buttonBackground(PanelAction kind,boolean pressed){boolean primary=kind==PanelAction.CONNECT,stop=kind==PanelAction.STOP;int color=primary?(pressed?0xff126880:0xff0e7899):stop?(pressed?0xff3b4755:0xff202d3b):(pressed?0xff263e52:0xff19293a);int stroke=primary?0xff35b8d3:stop?0xff465b6d:0xff344c60;GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(14));d.setStroke(dp(1),stroke);return d;}
 Button button(LinearLayout root, final String label, final Runnable action) {
  return button(root, PanelAction.SETTING, label, action);
 }
 Button button(LinearLayout root, final PanelAction kind, final String label, final Runnable action) {
  Button button = new Button(this);
  button.setText(label);
  button.setAllCaps(false);
  button.setTextSize(14);
  button.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
  button.setTextColor(kind == PanelAction.CONNECT ? 0xfff4fcff : 0xffe2edf6);
  StateListDrawable states = new StateListDrawable();
  states.addState(new int[]{android.R.attr.state_pressed}, buttonBackground(kind, true));
  states.addState(new int[]{}, buttonBackground(kind, false));
  button.setBackgroundDrawable(states);
  button.setPadding(dp(6), 0, dp(6), 0);
  button.setOnClickListener(new View.OnClickListener() {
   public void onClick(View view) {
    if (videoCalibration.isActive() && kind != PanelAction.STOP) return;
    if (kind == PanelAction.STOP || kind == PanelAction.CONNECT || kind == PanelAction.REPORT) {
     action.run();
     return;
    }
    if (busy || maintenance) {
     showOperation("Tunggu hingga proses selesai.");
     return;
    }
    if (connecting && !(videoReady && (FRAME_RATE_ACTION.equals(label)
            || CALL_VOLUME_ACTION.equals(label)))) {
     showOperation("Putuskan koneksi terlebih dahulu.");
     return;
    }
    action.run();
   }
  });
  boolean firstInRow = actionCount % 2 == 0;
  if (firstInRow) {
   actionRow = new LinearLayout(this);
   actionRow.setOrientation(LinearLayout.HORIZONTAL);
   LinearLayout.LayoutParams row = new LinearLayout.LayoutParams(-1, -2);
   row.topMargin = dp(10);
   root.addView(actionRow, row);
  }
  LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(0, dp(50), 1);
  if (firstInRow && !FRAME_RATE_ACTION.equals(label)) layout.rightMargin = dp(5);
  if (!firstInRow) layout.leftMargin = dp(5);
  actionRow.addView(button, layout);
  actionCount++;
  return button;
 }
 private void requestUsbBluetoothPermission(final UsbManager manager,final UsbDevice device){
  if(manager==null||device==null)return;
  if(permissionPending){
   if(sameUsbDevice(device,pendingUsbBtDevice)){
    pendingUsbBtOperation=UsbBtPermissionOperation.CONNECT;
   }
   return;
  }
  if(manager.hasPermission(device)){
   recordUsbBluetoothPermission("already_granted",device,true,true,-1);
   connectPort(device);
   return;
  }
  if(waitForBootUsbBluetoothGrant(device)||waitForProjectionDialog())return;

  final String resultAction=USB_BT_PERMISSION_ACTION+"."+UUID.randomUUID().toString();
  permissionPending=true;
  pendingUsbBtDevice=device;
  pendingUsbBtOperation=UsbBtPermissionOperation.CONNECT;
  pendingUsbBtPermissionAt=SystemClock.elapsedRealtime();
  clearBootAutoConnection();
  try{
   usbBtPermissionReceiver=new BroadcastReceiver(){
    public void onReceive(Context context,Intent intent){
     String action=intent.getAction();
     Object supplied=intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
     UsbDevice reported=supplied instanceof UsbDevice?(UsbDevice)supplied:null;
     if(!sameUsbDevice(device,reported)||!sameUsbDevice(pendingUsbBtDevice,reported))return;
     UsbDevice current=currentUsbDevice(manager,reported);
     if(UsbManager.ACTION_USB_DEVICE_DETACHED.equals(action)){
      if(current==null)finishUsbBluetoothPermission(device,null,"permission_device_detached");
      return;
     }
     if(!resultAction.equals(action))return;
     boolean allowed=intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED,false)
         &&current!=null&&manager.hasPermission(current);
     finishUsbBluetoothPermission(device,allowed?current:null,"permission_result");
    }
   };
   IntentFilter callbacks=new IntentFilter(resultAction);
   callbacks.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
   registerReceiver(usbBtPermissionReceiver,callbacks);
   Intent permissionIntent=new Intent(resultAction).setPackage(getPackageName());
   usbBtPermissionIntent=PendingIntent.getBroadcast(this,0,permissionIntent,PendingIntent.FLAG_ONE_SHOT);
   manager.requestPermission(device,usbBtPermissionIntent);
   recordUsbBluetoothPermission("request_sent",device,true,false,-1);
   showOperation("Izinkan akses USB ke adaptor Bluetooth.");
  }catch(RuntimeException error){
   clearUsbBluetoothPermission();
   resetPermissionConnectionRequest();
   try{record(this,"USB_BT_PERMISSION",new JSONObject().put("stage","permission_request_failed")
       .put("deviceVid",device.getVendorId()).put("devicePid",device.getProductId())
       .put("connectAfterGrant",true).put("errorType",error.getClass().getSimpleName()));}catch(Exception ignored){}
   showOperation("Permintaan akses USB gagal • "+error.getClass().getSimpleName());
  }
 }
 private boolean waitForBootUsbBluetoothGrant(UsbDevice device){
  if(!autoConnectArmed||!UsbBluetoothProbe.hasUsbAttachHandler(device.getVendorId(),device.getProductId()))return false;
  connectPending=true;
  recordBootWait("usb_system_grant");
  if(!bootUsbBtGrantWaiting){
   bootUsbBtGrantWaiting=true;
   recordUsbBluetoothPermission("waiting_for_system_grant",device,true,false,-1);
   showOperation("Menunggu izin USB. Tekan Hubungkan untuk meminta izin.");
  }
  // Android grants the default USB handler before starting its attach Activity.
  // Recheck the grant even when the OEM does not launch that Activity promptly.
  scheduleConnection(Math.min(BOOT_USB_BT_POLL_MS,Math.max(0,autoConnectDeadlineAt-SystemClock.elapsedRealtime())));
  return true;
 }
 static void onUsbBluetoothSystemGrant(Context context){
  SharedPreferences state=context.getSharedPreferences(BootAutoStartReceiver.PREFS,MODE_PRIVATE);
  if(state.getBoolean(USB_ATTACH_STOPPED_KEY,false))return;
  MainActivity owner=active;
  long now=SystemClock.elapsedRealtime();
  if(owner!=null&&!owner.closed){
   if(!owner.autoConnectArmed||owner.connecting||owner.permissionPending||now>=owner.autoConnectDeadlineAt)return;
   if(!owner.connectPending||owner.connectPendingSince==0)owner.connectPendingSince=now;
   owner.connectPending=true;
   owner.scheduleConnection(0);
   return;
  }
  if(!WiredService.currentConnectionId().isEmpty())return;
  String token=UUID.randomUUID().toString();
  state.edit().putString(USB_ATTACH_TOKEN_KEY,token).apply();
  try{
   context.startActivity(new Intent(context,MainActivity.class).putExtra("usb_attach_token",token)
       .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
  }catch(RuntimeException unavailable){
   state.edit().remove(USB_ATTACH_TOKEN_KEY).apply();
   android.util.Log.w("DiPlayUsb","Could not launch after system USB grant",unavailable);
  }
 }
 private void finishUsbBluetoothPermission(UsbDevice requested,UsbDevice granted,String stage){
  UsbBtPermissionOperation operation=pendingUsbBtOperation;
  long elapsed=SystemClock.elapsedRealtime()-pendingUsbBtPermissionAt;
  clearUsbBluetoothPermission();
  boolean connect=operation==UsbBtPermissionOperation.CONNECT;
  recordUsbBluetoothPermission(stage,requested,connect,granted!=null,elapsed);
  if(closed||operation==UsbBtPermissionOperation.CANCELLED)return;
  if(granted==null){
   resetPermissionConnectionRequest();
   showOperation("Izin USB belum diberikan. Tekan Hubungkan untuk mencoba lagi.");
  }else{
   authorizedUsbBtDevice=granted;
   connectPending=true;
   connectPendingSince=SystemClock.elapsedRealtime();
   if(resumed)scheduleConnection(0);
  }
 }
 private void clearUsbBluetoothPermission(){
  if(usbBtPermissionReceiver!=null){
   try{unregisterReceiver(usbBtPermissionReceiver);}catch(IllegalArgumentException ignored){}
   usbBtPermissionReceiver=null;
  }
  if(usbBtPermissionIntent!=null){
   usbBtPermissionIntent.cancel();
   usbBtPermissionIntent=null;
  }
  permissionPending=false;
  pendingUsbBtDevice=null;
  pendingUsbBtOperation=null;
  pendingUsbBtPermissionAt=0;
 }
 private void resetPermissionConnectionRequest(){
  clearRuntimeReconnect();
  requestStartedAt=0;
  vpnWaitMs=0;
  connectPending=false;
  connectPendingSince=0;
 }
 private void clearRuntimeReconnect(){
  if(runtimeReconnectPreviousId==null)return;
  runtimeReconnectPreviousId=null;
  unavailablePhonesOnReconnect=null;
  coldHandoffPeerOnReconnect=null;
  runtimeReconnectQueuedAt=0;
  authorizedUsbBtDevice=null;
 }

 private void recordRuntimeReconnect(String stage,String reason){
  try{record(this,"HYBRID_RUNTIME_RECOVERY",new JSONObject().put("stage",stage).put("reason",reason));}
  catch(Exception ignored){}
 }

 private boolean enqueueRuntimeReconnect(UsbDevice previous,String previousId,long now,ArrayList<String> unavailablePhones,
                                         long startedAt,String coldHandoffPeer){
  if(previous==null||closed)return false;
  boolean switchPhone=unavailablePhones!=null&&!unavailablePhones.isEmpty();
  boolean resumeColdHandoff=WirelessPhoneReconnect.isBluetoothAddress(coldHandoffPeer);
  boolean continuingSelection=switchPhone||resumeColdHandoff;
  if(continuingSelection&&!WirelessPhoneReconnect.canContinueSelection(startedAt,now))return false;
  UsbManager manager=(UsbManager)getSystemService(Context.USB_SERVICE);
  UsbDevice current=currentUsbDevice(manager,previous);
  if(current==null||!UsbBluetoothProbe.isCandidate(current)||!manager.hasPermission(current)){
   recordRuntimeReconnect("retry_skipped","adapter_or_permission_unavailable");
   return false;
  }
  clearHotspotRecovery();
  runtimeReconnectPreviousId=previousId;
  unavailablePhonesOnReconnect=switchPhone?unavailablePhones:null;
  coldHandoffPeerOnReconnect=resumeColdHandoff?coldHandoffPeer:null;
  if(continuingSelection)requestStartedAt=startedAt;
  runtimeReconnectQueuedAt=now;
  authorizedUsbBtDevice=current;
  connectPending=true;
  connectPendingSince=now;
  recordRuntimeReconnect("retry_queued",resumeColdHandoff?"first_pairing_handoff":
      switchPhone?"first_phone_not_projecting":"confirmed_runtime_failure");
  if(connectionProgress!=null)connectionProgress.resetForAttempt();
  setConnectionStage("BT_PHONE_RETRY","Menutup sesi lama sebelum menyambung ulang.");
  setProjectionMode(projectionMode);
  status.setText("Memulihkan CarPlay");
  showOperation(resumeColdHandoff?"Menyambungkan iPhone yang baru dipasangkan.":
      switchPhone?"Mencoba iPhone lain yang sudah dipasangkan.":"Akan menyambung ulang setelah sesi lama berakhir.");
  scheduleConnection(0);
  return true;
 }

 private boolean expireRuntimeReconnect(long now){
  if(runtimeReconnectPreviousId==null)return false;
  boolean selectionExpired=(unavailablePhonesOnReconnect!=null||coldHandoffPeerOnReconnect!=null)&&
      !WirelessPhoneReconnect.canContinueSelection(requestStartedAt,now);
  if(!selectionExpired&&now-runtimeReconnectQueuedAt<CONNECT_QUEUE_TIMEOUT_MS)return false;
  recordRuntimeReconnect("retry_expired","wait_for_resources");
  resetPermissionConnectionRequest();
  setProjectionMode(false);
  status.setText("Koneksi belum selesai");
  showOperation("Waktu habis. Tekan Hubungkan untuk mencoba lagi.");
  return true;
 }
 private void recordUsbBluetoothPermission(String stage,UsbDevice device,boolean connect,boolean granted,long elapsed){
  try{
   JSONObject details=new JSONObject().put("stage",stage).put("deviceVid",device.getVendorId())
       .put("devicePid",device.getProductId()).put("connectAfterGrant",connect).put("granted",granted);
   if(elapsed>=0)details.put("elapsedMs",elapsed);
   if("request_sent".equals(stage))details.put("alreadyGranted",false);
   record(this,"USB_BT_PERMISSION",details);
  }catch(Exception ignored){}
 }
 private static boolean sameUsbDevice(UsbDevice expected,UsbDevice actual){
  return expected!=null&&actual!=null&&expected.getVendorId()==actual.getVendorId()
      &&expected.getProductId()==actual.getProductId()&&expected.getDeviceId()==actual.getDeviceId()
      &&expected.getDeviceName().equals(actual.getDeviceName());
 }
 static UsbDevice currentUsbDevice(UsbManager manager,UsbDevice expected){
  if(manager==null||expected==null)return null;
  UsbDevice current=manager.getDeviceList().get(expected.getDeviceName());
  return sameUsbDevice(expected,current)?current:null;
 }
 void stopConnection(){
  if(videoCalibration.isActive()){videoCalibration.cancel();return;}
  stopConnectionCore(true);
 }
 void stopConnectionForCalibration(){stopConnectionCore(false);}
 private void stopConnectionCore(boolean userRequested){
  dismissWirelessPairing();
  wifiSetupRequest++;
  clearHotspotRecovery();
  if(userRequested)setForceSoftAp(preferredHotspot());
  recordAutoConnectDecision("queue_cancelled","user_stop",null,0);
  if(runtimeReconnectPreviousId!=null)recordRuntimeReconnect("retry_cancelled","user_stop");
  resetPermissionConnectionRequest();
  clearBootAutoConnection();
  if(userRequested)getSharedPreferences(BootAutoStartReceiver.PREFS,MODE_PRIVATE).edit()
      .putBoolean(USB_ATTACH_STOPPED_KEY,true).remove(USB_ATTACH_TOKEN_KEY).apply();
  authorizedUsbBtDevice=null;
  if(permissionPending)pendingUsbBtOperation=UsbBtPermissionOperation.CANCELLED;
  uiHandler.removeCallbacks(tryConnection);connectionId="stopped-"+UUID.randomUUID();WiredService.stop(this);connecting=false;videoReady=false;uiStage="STOPPED";setProjectionMode(false);show("Koneksi dihentikan.");showOperation("Tekan Hubungkan untuk menyambung lagi.");
 }
 void scheduleConnection(long delay) {
  uiHandler.removeCallbacks(tryConnection);
  if(closed)return;
  if(autoConnectArmed){
   long now=SystemClock.elapsedRealtime();
   delay=Math.min(Math.max(delay,autoConnectNotBefore-now),Math.max(0,autoConnectDeadlineAt-now));
  }
  uiHandler.postDelayed(tryConnection,delay);
 }
 void deferConnection(long delay) {
  if(autoConnectArmed){scheduleConnection(delay);return;}
  long now=SystemClock.elapsedRealtime();
  if(expireRuntimeReconnect(now))return;
  if(connectPendingSince==0)connectPendingSince=now;
  if(now-connectPendingSince>=CONNECT_QUEUE_TIMEOUT_MS){
   resetPermissionConnectionRequest();
   uiHandler.removeCallbacks(tryConnection);
   showOperation("Sesi lama sedang ditutup. Tunggu sebentar lalu tekan Hubungkan.");
   return;
  }
  scheduleConnection(delay);
 }
 private void deferServiceCleanup(){
  recordBootWait("service_cleanup");
  deferConnection(runtimeReconnectPreviousId!=null?RUNTIME_RECONNECT_POLL_MS:500L);
 }
 // Background worker used by the optional system diagnostics.
 interface Work{String run()throws Exception;}
 void task(final String phase,final Work job){if(busy)return;busy=true;showOperation("Memproses…");worker.execute(new Runnable(){public void run(){String msg;try{msg=job.run();}catch(Throwable e){msg="Proses gagal • "+e.getClass().getSimpleName();}final String result=msg;runOnUiThread(new Runnable(){public void run(){busy=false;if(!closed)showOperation(result);}});}});}
 void showOperation(String s){if(!closed&&operationStatus!=null){operationStatus.setText(s);operationStatus.setVisibility(View.VISIBLE);}}
 void show(String s){if(closed||s==null)return;if(connecting){status.setText("Menghubungkan iPhone");if(connectionProgress!=null)connectionProgress.setStage(uiStage,s);}else status.setText(s);}
 void setConnectionStage(String stage,String message){if(stage!=null&&!stage.isEmpty())uiStage=stage;if("CONNECT_START".equals(uiStage))probeAddress=null;else if("PHONE_START".equals(uiStage)){probeAddress=null;if(message!=null&&message.startsWith("PHONE_PROBE http://")){String candidate=message.substring("PHONE_PROBE ".length()).trim();if(candidate.length()<=96&&candidate.endsWith(":7001")&&candidate.indexOf(' ')<0)probeAddress=candidate;}}else if("VIDEO_READY".equals(uiStage)||"FAILED".equals(uiStage)||"DISCONNECTED".equals(uiStage)||"STOPPED".equals(uiStage))probeAddress=null;if(connectionProgress!=null)connectionProgress.setStage(uiStage,message);if(status!=null)status.setText("VIDEO_READY".equals(uiStage)?"CarPlay tersambung":"Menghubungkan iPhone");if(connecting&&operationStatus!=null&&probeAddress!=null){operationStatus.setText("Periksa jaringan di Safari • "+probeAddress+" (opsional)");operationStatus.setVisibility(View.VISIBLE);}}
 void refreshVideoBlank(){
  if(videoBlank!=null)videoBlank.setVisibility(connecting&&videoReady?View.GONE:View.VISIBLE);
  if(projectionTouch!=null)projectionTouch.setEnabled(resumed&&projectionMode&&connecting&&videoReady&&isProjectionSurfaceReady());
 }
 void setProjectionMode(boolean enabled){
  projectionMode=enabled;
  refreshVideoBlank();
  controls.setVisibility(enabled?View.GONE:View.VISIBLE);
  boolean projectionPending=connecting||runtimeReconnectPreviousId!=null;
  if(!enabled&&projectionPending)showOperation(videoReady?"Tekan Hubungkan untuk kembali ke CarPlay.":"Tekan Hubungkan untuk melihat progres.");
  if(connectionProgress!=null){
   connectionProgress.setVisibility(enabled&&projectionPending&&!videoReady?View.VISIBLE:View.GONE);
  }
  if(enabled)getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
  else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
  preview.post(new Runnable(){public void run(){if(!closed)try{record(MainActivity.this,"projection_layout",new JSONObject().put("projectionMode",projectionMode).put("panelVisible",controls.getVisibility()==View.VISIBLE).put("surfaceWidth",preview.getWidth()).put("surfaceHeight",preview.getHeight()).put("windowWidth",preview.getRootView().getWidth()).put("windowHeight",preview.getRootView().getHeight()));}catch(Exception ignored){}}});
 }
 static final class ProjectionSurface extends SurfaceView {
  private ProjectionConfig config;
  ProjectionSurface(Context context,ProjectionConfig config){super(context);setProjectionConfig(config);}
  void setProjectionConfig(ProjectionConfig next){
   if(config!=null&&config.width==next.width&&config.height==next.height)return;
   config=next;
   getHolder().setFixedSize(config.width,config.height);
   requestLayout();
  }
  protected void onMeasure(int widthSpec,int heightSpec){
   int width=View.MeasureSpec.getSize(widthSpec),height=View.MeasureSpec.getSize(heightSpec);
   setMeasuredDimension(config.fitWidth(width,height),config.fitHeight(width,height));
  }
 }
 static void record(Context c,String name,JSONObject details)throws Exception{
  if("WHEEL_KEY".equals(name)&&details.has("keyCode")){
   int code=details.optInt("keyCode",-1);
   if(!isWheelDiagnosticKey(code)&&!(isLegacyVendorKeyCode(code)&&
    "vendor_nontext".equals(details.optString("keyCandidate"))))return;
  }
  DiagnosticLog.record(c,name,details);
 }

 private void requestManualConnection(){
  if(connecting||runtimeReconnectPreviousId!=null){setProjectionMode(true);return;}
  if(permissionPending||(connectPending&&!autoConnectArmed)){
   showOperation("Menyiapkan koneksi…");
   return;
  }
  if(busy||maintenance){showOperation("Tunggu hingga proses selesai.");return;}
  if(WiredService.currentConnectionId().length()>0){
   restoreConnection();
   showOperation("Koneksi CarPlay dipulihkan.");
   return;
  }
  setForceSoftAp(preferredHotspot());
  UsbManager manager = (UsbManager) getSystemService(Context.USB_SERVICE);
  List<UsbDevice> adapters = UsbBluetoothProbe.candidates(manager);
  for (UsbDevice adapter : adapters) {
   if (UsbBluetoothProbe.usesBundledRtl8761BuFirmware(adapter.getVendorId(), adapter.getProductId())) {
    // Hotspot configuration is checked by the service after Bluetooth pairing on CM390.
    enqueueManualConnection();
    return;
   }
  }
  checkWifiSetup(WifiPurpose.CONNECT);
 }

 private void enqueueManualConnection() {
  canReviewWifi = false;
  clearBootAutoConnection();
  connectPending=true;
  connectPendingSince=SystemClock.elapsedRealtime();
  scheduleConnection(0);
 }
 final Runnable tryConnection=new Runnable(){public void run(){
  if(closed||!connectPending)return;
  if(!resumed){recordBootWait("activity_background");return;}
  if(!uiBuilt)return; // buildMainContent schedules the pending request once the views are ready.
  if(permissionPending){recordBootWait("usb_permission_dialog");return;}
  long now=SystemClock.elapsedRealtime();
  if(expireRuntimeReconnect(now))return;
  String serviceId=WiredService.currentConnectionId();
  if(!serviceId.isEmpty()&&serviceId.equals(runtimeReconnectPreviousId)){
   deferServiceCleanup();
   return;
  }
  if(connecting||!serviceId.isEmpty()){
   clearRuntimeReconnect();
   connectPending=false;connectPendingSince=0;restoreConnection();return;
  }
  if(expireBootAutoConnection(now))return;
  if(autoConnectArmed&&now<autoConnectNotBefore){scheduleConnection(0);return;}
  if(busy||maintenance){recordBootWait("ui_busy");deferConnection(500);return;}
  if(WiredService.isBusy()){deferServiceCleanup();return;}
  connectPending=false;connectPendingSince=0;
  requestConnection();
 }};
 private boolean expireBootAutoConnection(long now) {
  if(!autoConnectArmed||now<autoConnectDeadlineAt)return false;
  recordAutoConnectDecision("queue_expired",autoConnectWaitReason.isEmpty()?"no_ready_trigger":autoConnectWaitReason,null,0);
  clearBootAutoConnection();
  resetPermissionConnectionRequest();
  showOperation("Waktu koneksi otomatis habis. Tekan Hubungkan.");
  return true;
 }
 void requestConnection(){
  if(connecting||permissionPending)return;
  if(expireRuntimeReconnect(SystemClock.elapsedRealtime()))return;
  if(expireBootAutoConnection(SystemClock.elapsedRealtime()))return;
  if(!resumed||!uiBuilt){connectPending=true;return;}
  if(WiredService.isBusy()){connectPending=true;deferServiceCleanup();return;}
  if(requestStartedAt==0){
   requestStartedAt=autoConnectArmed?autoConnectDeadlineAt-BOOT_AUTO_CONNECT_WINDOW_MS:SystemClock.elapsedRealtime();
  }
  if(authorizedUsbBtDevice!=null||runtimeReconnectPreviousId!=null){
   UsbManager manager=(UsbManager)getSystemService(Context.USB_SERVICE);
   UsbDevice current=currentUsbDevice(manager,authorizedUsbBtDevice);
   authorizedUsbBtDevice=null;
   if(current!=null&&manager.hasPermission(current)){connectPort(current);return;}
   boolean recoveryCancelled=runtimeReconnectPreviousId!=null;
   if(recoveryCancelled)recordRuntimeReconnect("retry_cancelled","adapter_or_permission_unavailable");
   resetPermissionConnectionRequest();
   if(recoveryCancelled){setProjectionMode(false);status.setText("Koneksi belum selesai");}
   showOperation("Adaptor USB terlepas atau izin berakhir. Hubungkan kembali.");
   return;
  }
  connectUsingUsbBluetooth();
 }
 protected void onNewIntent(Intent i){
  super.onNewIntent(i);
  setIntent(i);
  boolean bootAuthorized=consumeBootLaunch(i);
  boolean autoLaunch=bootAuthorized||consumeUsbAttachLaunch(i);
  if(autoLaunch&&!connecting&&!connectPending&&!videoCalibration.isActive())armBootAutoConnection(SystemClock.elapsedRealtime());
  recordBootLaunch(bootAuthorized,autoLaunch);
  if(autoLaunch&&uiBuilt&&resumed)scheduleConnection(0);
 }
 protected void onResume(){super.onResume();resumed=true;if(uiBuilt){restoreConnection();refreshVideoBlank();lifecycle("resume");}else recordStartup("activity_resumed_before_content");if(connectPending)scheduleConnection(0);if(videoCalibration.isActive())videoCalibration.onResume();else continueHotspotRecovery();}
 @Override public void onWindowFocusChanged(boolean focused){
  super.onWindowFocusChanged(focused);
  if(focused&&!videoCalibration.isActive())continueHotspotRecovery();
  if(closed)return;
  try{
   final JSONObject details=new JSONObject().put("keyPath","activity_dispatch")
    .put("keyDecision",focused?"observer_focused":"observer_unfocused")
    .put("keyWindowFocused",focused).put("projectionReady",WiredService.isVideoReady())
    .put("connection",WiredService.currentConnectionId()).put("uptimeMs",SystemClock.elapsedRealtime());
   worker.execute(new Runnable(){public void run(){
    try{record(MainActivity.this,"WHEEL_KEY",details);}catch(Exception ignored){}
   }});
  }catch(Exception ignored){}
 }
 protected void onPause(){resumed=false;dismissWirelessPairing();if(vehicleCapabilityCheck!=null)vehicleCapabilityCheck.dismiss();if(projectionTouch!=null)projectionTouch.setEnabled(false);videoCalibration.onPause();if(hotspotSettingsReturnPurpose!=null)leftForHotspotSettings=true;if(hotspotPrompt!=null)hotspotPrompt.dismiss();if(connectPending&&!connecting)recordBootWait("activity_background");if(uiBuilt){lifecycle("pause");if(preview!=null)WiredService.detachSurface(this);}uiHandler.removeCallbacks(tryConnection);super.onPause();}
 protected void onStop(){if(uiBuilt)lifecycle("background");super.onStop();}
 public static boolean wheelProbeActive(){return false;}
 static boolean isWheelDiagnosticKey(int code){
  return code==KeyEvent.KEYCODE_VOLUME_UP||code==KeyEvent.KEYCODE_VOLUME_DOWN||
   code==KeyEvent.KEYCODE_VOLUME_MUTE||code==KeyEvent.KEYCODE_MUTE||
   code==KeyEvent.KEYCODE_CALL||code==KeyEvent.KEYCODE_ENDCALL||
   code==KeyEvent.KEYCODE_MEDIA_STOP||code==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD||
   code==KeyEvent.KEYCODE_MEDIA_REWIND||code==KeyEvent.KEYCODE_MEDIA_RECORD||
   CarPlayMediaButton.INSTANCE.forKeyCode(code,true)!=null||
   CarPlayMediaButton.INSTANCE.opensSiri(code)||CarPlayMediaButton.INSTANCE.opensSiriWhileCarPlay(code);
 }
 static boolean isLegacyVendorKeyCode(int code){return Build.VERSION.SDK_INT==17&&code>=300&&code<=511;}
 private boolean isProjectedVendorKey(KeyEvent event){
  return isLegacyVendorKeyCode(event.getKeyCode())&&projectionMode&&hasWindowFocus()&&
   WiredService.isVideoReady()&&event.getScanCode()>0&&
   (event.getFlags()&(KeyEvent.FLAG_SOFT_KEYBOARD|KeyEvent.FLAG_VIRTUAL_HARD_KEY))==0&&
   !event.isPrintingKey()&&event.getUnicodeChar()==0;
 }
 public boolean dispatchKeyEvent(KeyEvent event){
  int code=event.getKeyCode();boolean handled=false;String decision="pass_through";
  if(WiredService.consumeWheelDuplicate(code)){handled=true;decision="duplicate_suppressed";}
  else if(code==KeyEvent.KEYCODE_VOLUME_UP||code==KeyEvent.KEYCODE_VOLUME_DOWN){
   if(event.getAction()==KeyEvent.ACTION_DOWN){WiredService.adjustCarPlayVolume(code==KeyEvent.KEYCODE_VOLUME_UP?android.media.AudioManager.ADJUST_RAISE:android.media.AudioManager.ADJUST_LOWER);decision="volume_adjusted";}else decision="volume_release";
   handled=WiredService.isVideoReady();if(!handled)decision="volume_passthrough";
  }else if(event.getAction()==KeyEvent.ACTION_UP&&event.getRepeatCount()==0){
   handled=WiredService.sendWheelKey(code,"activity_dispatch");decision=handled?"wheel_accepted":"wheel_unmapped_or_unavailable";
  }else if(event.getAction()==KeyEvent.ACTION_DOWN)decision="key_down_observed";
  boolean delivered=handled||super.dispatchKeyEvent(event);
  if(event.getRepeatCount()<=1&&
   (event.getAction()==KeyEvent.ACTION_DOWN||event.getAction()==KeyEvent.ACTION_UP)){
   boolean known=isWheelDiagnosticKey(code);
   try{
    if(known||isProjectedVendorKey(event))record(this,"WHEEL_KEY",new JSONObject()
     .put("keyPath","activity_dispatch").put("keyCandidate",known?"known_control":"vendor_nontext")
     .put("keyCode",code).put("keyScanCode",event.getScanCode()).put("keyAction",event.getAction())
     .put("keyRepeatCount",event.getRepeatCount()).put("keySource",event.getSource()).put("keyFlags",event.getFlags())
     .put("keyDecision",decision).put("keyHandled",delivered).put("keyConsumedByDiPlay",handled)
     .put("keyWindowFocused",hasWindowFocus()).put("projectionReady",WiredService.isVideoReady())
     .put("connection",WiredService.currentConnectionId())
     .put("keyIsSiriCandidate",CarPlayMediaButton.INSTANCE.opensSiri(code)||
      CarPlayMediaButton.INSTANCE.opensSiriWhileCarPlay(code)));
   }catch(Exception ignored){}
  }
  return delivered;
 }
 void lifecycle(String event){try{record(this,"PROJECTION_UI",new JSONObject().put("event",event).put("connection",connectionId).put("surfaceValid",preview!=null&&preview.getHolder().getSurface().isValid()));}catch(Exception ignored){}}
 void restoreConnection(){
  String id=WiredService.currentConnectionId();
  if(id.length()>0){
   if(id.equals(runtimeReconnectPreviousId))return;
   clearRuntimeReconnect();
   boolean restored=!connecting||!id.equals(connectionId);
   connectionId=id;connecting=true;connectPending=false;connectPendingSince=0;
   setForceSoftAp(WiredService.usesSoftApForConnection(id));
   videoReady=WiredService.isVideoReady();probeAddress=WiredService.currentProbeUrl();
   uiStage=videoReady?"VIDEO_READY":WiredService.currentProgressStage();
   String progressMessage=WiredService.currentProgressMessage();
   if(probeAddress!=null&&"PHONE_START".equals(uiStage))progressMessage="PHONE_PROBE "+probeAddress;
   ProjectionConfig activeProjection=WiredService.currentProjectionConfig();
   if(activeProjection!=null)preview.setProjectionConfig(activeProjection);
   if(preview.getHolder().getSurface().isValid())WiredService.attachSurface(this,preview.getHolder().getSurface());
   if(restored){setConnectionStage(uiStage,progressMessage);setProjectionMode(true);}
  }else if(connecting){
   connecting=false;connectPending=false;connectPendingSince=0;videoReady=false;probeAddress=null;
   setProjectionMode(false);
  }
 }

 private void recordUsbBluetoothScan(int candidateCount,int deviceCount){
  long now=SystemClock.elapsedRealtime();
  usbBtScanAttempt++;
  boolean changed=candidateCount!=lastUsbBtCandidateCount||deviceCount!=lastUsbBtDeviceCount;
  boolean found=candidateCount>0;
  boolean due=lastUsbBtScanLoggedAt==0||now-lastUsbBtScanLoggedAt>=5000L;
  if(!changed&&!due)return;
  long autoElapsed=autoConnectArmed?Math.max(0,now-(autoConnectDeadlineAt-BOOT_AUTO_CONNECT_WINDOW_MS)):-1;
  String stage=found?"candidate_found":autoConnectArmed&&now<autoConnectDeadlineAt?"waiting_for_candidate":"candidate_missing";
  try{record(this,"USB_BT_CONNECT_SCAN",new JSONObject().put("stage",stage)
      .put("candidateCount",candidateCount).put("usbDeviceCount",deviceCount)
      .put("scanAttempt",usbBtScanAttempt).put("autoConnectRequested",autoConnectArmed)
      .put("autoConnectElapsedMs",autoElapsed)
      .put("autoConnectRemainingMs",autoConnectArmed?Math.max(0,autoConnectDeadlineAt-now):-1)
      .put("elapsedMs",now));}catch(Exception ignored){}
  lastUsbBtScanLoggedAt=now;
  lastUsbBtCandidateCount=candidateCount;
  lastUsbBtDeviceCount=deviceCount;
 }
 void connectUsingUsbBluetooth(){
  final UsbManager manager=(UsbManager)getSystemService(Context.USB_SERVICE);
  Map<String,UsbDevice> attached=manager==null?Collections.<String,UsbDevice>emptyMap():manager.getDeviceList();
  final List<UsbDevice> devices=new ArrayList<UsbDevice>();
  for(UsbDevice device:attached.values()){
   if(UsbBluetoothProbe.isCandidate(device))devices.add(device);
  }
  recordUsbBluetoothScan(devices.size(),attached.size());
  if(devices.isEmpty()){
   long now=SystemClock.elapsedRealtime();
   if(autoConnectArmed&&now<autoConnectDeadlineAt){
    connectPending=true;
    recordBootWait("usb_adapter_absent");
    if(connectPendingSince==0)connectPendingSince=now;
    showOperation("Menunggu adaptor USB…");
    scheduleConnection(Math.min(1200L,autoConnectDeadlineAt-now));
    return;
   }
   clearBootAutoConnection();
   requestStartedAt=0;
   showOperation("CM390 / CM591 belum terdeteksi. Pasang adaptor USB lalu coba lagi.");
   return;
  }
  if(devices.size()==1){requestUsbBluetoothPermission(manager,devices.get(0));return;}
  if(autoConnectArmed){
   UsbDevice cm591=null;
   for(UsbDevice candidate:devices){
    if(!UsbBluetoothProbe.isKnownAts2851(candidate.getVendorId(),candidate.getProductId()))continue;
    if(cm591!=null){cm591=null;break;}
    cm591=candidate;
   }
   if(cm591!=null){requestUsbBluetoothPermission(manager,cm591);return;}
   recordAutoConnectDecision("queue_cancelled","usb_selection_required",null,0);
   clearBootAutoConnection();
   resetPermissionConnectionRequest();
   showOperation("Ada beberapa adaptor. Tekan Hubungkan untuk memilih.");
   return;
  }
  if(waitForProjectionDialog())return;
  final String[] labels=new String[devices.size()];
  for(int i=0;i<devices.size();i++)labels[i]=UsbBluetoothProbe.label(devices.get(i),manager);
  new AlertDialog.Builder(this).setTitle("Pilih adaptor Bluetooth untuk CarPlay")
      .setItems(labels,new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int which){
       requestUsbBluetoothPermission(manager,devices.get(which));
      }})
      .setNegativeButton("Batal",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int which){
       requestStartedAt=0;vpnWaitMs=0;
      }})
      .setOnCancelListener(new DialogInterface.OnCancelListener(){public void onCancel(DialogInterface d){
       requestStartedAt=0;vpnWaitMs=0;
      }}).show();
 }
 void connectPort(UsbDevice usbBtDevice){connectPort(usbBtDevice,0);}
 void connectPort(UsbDevice usbBtDevice,int benchmarkFps){
  if(connecting){showOperation("Tekan Putuskan sebelum mencoba lagi.");return;}
  boolean runtimeReconnect=runtimeReconnectPreviousId!=null;
  if(!resumed||!uiBuilt){
   authorizedUsbBtDevice=usbBtDevice;
   connectPending=true;
   return; // The resumed activity verifies the same adapter and grant again.
  }
  if(requestStartedAt==0)requestStartedAt=SystemClock.elapsedRealtime();
  ArrayList<String> unavailablePhones=unavailablePhonesOnReconnect;
  String coldHandoffPeer=coldHandoffPeerOnReconnect;
  clearRuntimeReconnect();
  currentWifiPurpose=WifiPurpose.CONNECT;
  bootUsbBtGrantWaiting=false;
  connectionId=UUID.randomUUID().toString();
  connecting=true;videoReady=false;probeAddress=null;uiStage="CONNECT_START";
  ProjectionConfig projectionConfig=ProjectionConfig.detect(this);
  preview.setProjectionConfig(projectionConfig);
  if(connectionProgress!=null)connectionProgress.resetForAttempt();
  setConnectionStage(uiStage,"");
  setProjectionMode(!runtimeReconnect||projectionMode);
  onProjectionSurfaceAvailable();
  boolean p2p=prefersWifiDirect();
  showOperation(p2p ? "Menyiapkan Wi-Fi Direct dan Bluetooth…" : "Menyiapkan hotspot HU dan Bluetooth…");
  try{record(this,"NETWORK_BACKEND_SELECTED",new JSONObject().put("backend",p2p?"android_wifi_p2p_go":"android_wifi_softap").put("transportMode",p2p?"usb_bt_p2p_data":"usb_bt_softap_data").put("vpnRequired",false).put("ipv4",true).put("tcp",true).put("udp",true).put("uptimeMs",SystemClock.elapsedRealtime()));}catch(Exception ignored){}
  try{
   Intent launch=new Intent(this,WiredService.class).putExtra("connection_id",connectionId)
       .putExtra("request_started_at",requestStartedAt).putExtra("usb_bt_device",usbBtDevice)
        .putExtra("boot_auto_connect",autoConnectArmed)
        .putExtra("runtime_reconnect",runtimeReconnect).putExtra(EXTRA_FORCE_SOFTAP,forceSoftAp);
   projectionConfig.writeTo(launch);
   if(unavailablePhones!=null)launch.putStringArrayListExtra(EXTRA_UNAVAILABLE_IPHONES,unavailablePhones);
   if(coldHandoffPeer!=null)launch.putExtra(EXTRA_COLD_HANDOFF_PEER,coldHandoffPeer);
   if(benchmarkFps>0)launch.putExtra(WiredService.EXTRA_BENCHMARK_FPS,benchmarkFps);
   startService(launch);
   if(runtimeReconnect)recordRuntimeReconnect("service_launch","same_authorized_adapter");
   recordAutoConnectDecision("service_launch","usb_ready",null,0);
   resetBootWaitEvidence();
  }catch(RuntimeException e){
   if(runtimeReconnect)recordRuntimeReconnect("retry_failed","service_start_exception");
   recordAutoConnectDecision("service_launch_failed","service_start_exception",e.getClass().getSimpleName(),0);
   clearBootAutoConnection();resetPermissionConnectionRequest();connecting=false;setProjectionMode(false);
   show("Gagal memulai. Coba lagi.");
  }
 }
 private static String connectionFailureSummary(String message) {
  if (message == null) return "Koneksi gagal. Lihat Diagnostik koneksi.";
  if (message.contains("HU_BT_SCAN_UNCONFIRMED")) return "CM390 belum mengonfirmasi mode penemuan. Periksa Diagnostik koneksi.";
  if (message.contains("HU_BT_PAIRING_TIMEOUT")) return "Waktu pemasangan habis. Tekan Hubungkan dan pilih HUPLAY di CarPlay pada iPhone.";
  if (message.contains("AuthenticationFailed")) return "iPhone menolak autentikasi aksesori MFi.";
  if (message.contains("iAP2")) return "Negosiasi iAP2 belum selesai. Periksa koneksi iPhone.";
  if (message.contains("HCI")) return "CM390 belum siap. Periksa izin USB dan pasang kembali adaptor.";
  if (message.contains("Bluetooth")) return "Koneksi Bluetooth gagal. Periksa pasangan di iPhone.";
  return "Koneksi gagal. Lihat tahap terakhir di Diagnostik koneksi.";
 }
 final BroadcastReceiver portStatus=new BroadcastReceiver(){
  public void onReceive(Context context,Intent intent){
   Object recoveryDevice=intent.getParcelableExtra("runtime_retry_device");
   handleConnectionStatus(intent.getStringExtra("connection_id"),intent.getStringExtra("stage"),
       intent.getStringExtra("message"),intent.getBooleanExtra("boot_retryable",false),
       recoveryDevice instanceof UsbDevice?(UsbDevice)recoveryDevice:null,
       intent.getStringArrayListExtra(EXTRA_UNAVAILABLE_IPHONES),intent.getLongExtra("request_started_at",0),
       intent.getStringExtra(EXTRA_COLD_HANDOFF_PEER));
  }
 };

 private void handleConnectionStatus(String id,String stage,String message,boolean bootRetryable,UsbDevice recoveryDevice,
                                     ArrayList<String> unavailablePhones,long startedAt,String coldHandoffPeer){
  if(id==null||id.isEmpty()||!id.equals(connectionId)||stage==null)return;
  if("WIFI_DIRECT_FALLBACK".equals(stage)){
   setForceSoftAp(true);
   showOperation("Wi-Fi Direct belum siap. Memeriksa hotspot HU.");
  }
  setConnectionStage(stage,message);
  if("VIDEO_READY".equals(stage)){
   clearHotspotRecovery();
   recordAutoConnectDecision("auto_projection_ready","first_frame",null,0);
   clearBootAutoConnection();
   videoReady=true;
   // The user may have opened the controls while waiting for the first picture.
   setProjectionMode(projectionMode);
   return;
  }
  if(!"DISCONNECTED".equals(stage)&&!"STOPPED".equals(stage)&&!"FAILED".equals(stage))return;

  long now=SystemClock.elapsedRealtime();
  boolean explicitContinuation=WirelessPhoneReconnect.isBluetoothAddress(coldHandoffPeer)||
      (unavailablePhones!=null&&!unavailablePhones.isEmpty());
  boolean retry="FAILED".equals(stage)&&bootRetryable&&!explicitContinuation&&autoConnectArmed&&!autoConnectRetryUsed
      &&now+BOOT_AUTO_RETRY_DELAY_MS<autoConnectDeadlineAt;
  if("FAILED".equals(stage)){
   if(retry)recordAutoConnectDecision("retry_queued","transient_failure",null,BOOT_AUTO_RETRY_DELAY_MS);
   else{
    String reason=!bootRetryable?"failure_not_retryable":autoConnectRetryUsed?"retry_already_used":"window_exhausted";
    recordAutoConnectDecision("retry_skipped",reason,null,0);
   }
  }else recordAutoConnectDecision("auto_projection_ended","DISCONNECTED".equals(stage)?"disconnected":"stopped",null,0);

  // A later STOPPED from cleanup must not clear a new Connect request.
  connectionId="";
  connectPending=false;
  connectPendingSince=0;
  requestStartedAt=0;
  vpnWaitMs=0;
  connecting=false;
  videoReady=false;

  if(videoCalibration.connectionEnded(id))return;

  if(retry){
   setProjectionMode(false);
   autoConnectRetryUsed=true;
   autoConnectNotBefore=now+BOOT_AUTO_RETRY_DELAY_MS;
   connectPending=true;
   connectPendingSince=now;
   status.setText("Menyambungkan ulang");
   showOperation("HUPLAY akan mencoba sekali lagi.");
   scheduleConnection(0);
   return;
  }
  clearBootAutoConnection();
  if("FAILED".equals(stage)&&enqueueRuntimeReconnect(recoveryDevice,id,now,unavailablePhones,startedAt,coldHandoffPeer))return;
  setProjectionMode(false);

  if("FAILED".equals(stage)){
   dismissWirelessPairing();
   if (message != null && message.contains("HU_BT_KEY_MISSING")) {
    status.setText("Bluetooth • kunci pasangan hilang (0x06)");
    showOperation("Tekan Pasangkan ulang. Lupakan HUPLAY di Bluetooth dan CarPlay iPhone, lalu hubungkan lagi.");
    return;
   }
   if (message != null && message.contains("HU_MFI_UNAVAILABLE")) {
    status.setText("CarPlay memerlukan identitas aksesori");
    showOperation("Bluetooth dan iAP2 sudah siap. Pilih identitas yang berizin di Identitas MFi.");
    return;
   }
   status.setText("Koneksi belum selesai");
   canReviewWifi=message!=null&&message.startsWith(WIFI_REVIEW_FAILURE);
   if(message!=null&&message.startsWith(P2P_HOTSPOT_ACTIVE_FAILURE)){
    String detail=message.substring(P2P_HOTSPOT_ACTIVE_FAILURE.length()).split(" → ",2)[0];
    queueHotspotPrompt(detail,null,true);
   }else if(message!=null&&message.startsWith(P2P_CONNECTION_FAILURE)){
    String detail=message.substring(P2P_CONNECTION_FAILURE.length()).split(" → ",2)[0];
    showOperation(detail);
   }else if(message!=null&&message.startsWith(WIFI_OPEN_FAILURE)){
    setForceSoftAp(true);
    String detail=message.substring(WIFI_OPEN_FAILURE.length()).split(" → ",2)[0];
    queueHotspotPrompt(detail,currentWifiPurpose,false);
   }else if(canReviewWifi){
    setForceSoftAp(true);
    String detail=message.substring(WIFI_REVIEW_FAILURE.length()).split(" → ",2)[0];
    showOperation(detail+" Tekan Hubungkan untuk mencoba lagi.");
   }else{
    showOperation(connectionFailureSummary(message));
   }
  }else if("DISCONNECTED".equals(stage)){
   status.setText("Koneksi terputus");
   showOperation("Periksa adaptor USB, Bluetooth dan Wi-Fi iPhone lalu sambungkan ulang.");
  }else{
   status.setText("Berhenti");
   showOperation("Tekan Hubungkan untuk menyambung lagi.");
  }
 }

 public void onBackPressed(){if(videoCalibration.isActive()){videoCalibration.cancel();return;}if(projectionMode){setProjectionMode(false);return;}if(connecting||runtimeReconnectPreviousId!=null){setProjectionMode(true);return;}super.onBackPressed();}
 @Override protected void onSaveInstanceState(Bundle state) {
  super.onSaveInstanceState(state);
  if (pendingHuReport != null) state.putString("hu_pending_report", pendingHuReport);
 }

 @Override protected void onActivityResult(int request, int code, Intent data) {
  super.onActivityResult(request,code,data);
  if (request != SAVE_HU_DIAGNOSTICS) return;
  final String report = pendingHuReport;
  pendingHuReport = null;
  if (code != RESULT_OK || data == null || data.getData() == null || report == null) return;
  worker.execute(new Runnable() {
   @Override public void run() {
    String message;
    try {
     OutputStream out = getContentResolver().openOutputStream(data.getData());
     if (out == null) throw new IOException("Dokumen tidak tersedia");
     try {
      out.write(report.getBytes("UTF-8"));
     } finally {
      out.close();
     }
     message = "Log koneksi tersimpan.";
    } catch (Exception error) {
     message = "Gagal menyimpan log koneksi.";
    }
    postHuStatus(message);
   }
  });
 }
 static JSONArray snapshot(Context c)throws Exception{return DiagnosticLog.snapshot(c);}
 static void acknowledge(Context c,JSONArray rows)throws Exception{DiagnosticLog.acknowledge(c,rows);}
 String asset(String name)throws Exception{BufferedReader r=new BufferedReader(new InputStreamReader(getAssets().open(name),"UTF-8"));try{return r.readLine().trim();}finally{r.close();}}
  public void onDestroy(){dismissWirelessPairing();if(connectPending&&!connecting)recordAutoConnectDecision("queue_cancelled","activity_destroyed",null,0);closed=true;videoCalibration.destroy();if(frameRateDialog!=null)frameRateDialog.dismiss();if(callPlaybackDialog!=null)callPlaybackDialog.dismiss();clearRuntimeReconnect();clearHotspotRecovery();OnlineUpdate.cancel(this);startupBuilding=false;connectPending=false;connectPendingSince=0;uiHandler.removeCallbacksAndMessages(null);if(preview!=null)WiredService.detachSurface(this);if(active==this)active=null;if(portReceiverRegistered)try{unregisterReceiver(portStatus);}catch(Exception ignored){}clearUsbBluetoothPermission();authorizedUsbBtDevice=null;worker.shutdown();super.onDestroy();}
}
