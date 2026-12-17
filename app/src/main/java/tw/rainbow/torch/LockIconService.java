package tw.rainbow.torch;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CameraCharacteristics;
import android.app.KeyguardManager;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.widget.ImageView;

public class LockIconService extends AccessibilityService {
    private final Handler h=new Handler(Looper.getMainLooper());
    private WindowManager wm; private KeyguardManager kg; private PowerManager pm;
    private SharedPreferences prefs; private ImageView icon; private boolean registered, credentialScreen;
    private boolean volumeHeld, volumeFired, torchPending, torchRegistered, torchOwned;
    private long volumeDownTime;
    private boolean startedWithScreenOff;
    private boolean earlyAttempt, releasedDuringQuery, retryOnRelease;
    private long pressGeneration, queryGeneration;
    private String triggerSource="";
    private PowerManager.WakeLock holdWake;
    private boolean fastMode(){return prefs!=null&&prefs.getBoolean("volume_off_fast",false);}
    private void acquireWake(){
        try{if(holdWake==null){holdWake=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"RainbowTorch:ExperimentalHold");holdWake.setReferenceCounted(false);}holdWake.acquire(6500L);}catch(RuntimeException ignored){}
    }
    private void releaseWake(){try{if(holdWake!=null&&holdWake.isHeld())holdWake.release();}catch(RuntimeException ignored){}}

    private CameraManager shortcutCamera;
    private String shortcutCameraId;
    private final Runnable longPress=()->{
        if(volumeHeld&&!volumeFired&&keyAllowed()&&(!startedWithScreenOff||fastMode()))fireVolume("計時器",true);
    };
    private final Runnable torchTimeout=()->finishQuery(false,"無法取得閃光燈狀態");
    private final CameraManager.TorchCallback shortcutCallback=new CameraManager.TorchCallback(){
        @Override public void onTorchModeChanged(String id,boolean enabled){
            if(!id.equals(shortcutCameraId))return;
            if(torchPending){
                try{
                    if(!keyAllowed()){finishQuery(false,"已離開鎖定畫面");return;}
                    shortcutCamera.setTorchMode(id,!enabled);
                    torchOwned=!enabled;
                    finishQuery(true,(pm.isInteractive()?"亮屏":"熄屏")+"／"+triggerSource+(enabled?"：已送出關燈指令":"：已送出亮燈指令"));
                }catch(Exception e){finishQuery(false,"閃光燈受限："+e.getClass().getSimpleName());}
            }
        }
        @Override public void onTorchModeUnavailable(String id){
            if(id.equals(shortcutCameraId)&&torchPending)finishQuery(false,"閃光燈不可用，可能正在使用相機");
        }
    };
    private boolean keyAllowed(){return prefs!=null&&prefs.getBoolean("volume_shortcut",false)&&kg!=null&&kg.isKeyguardLocked()&&pm!=null&&(pm.isInteractive()||prefs.getBoolean("volume_screen_off",false))&&!credentialScreen;}
    private void volumeStatus(String text){if(prefs!=null)prefs.edit().putString("volume_status",text).apply();}
    private void cancelVolume(){volumeHeld=false;volumeFired=false;volumeDownTime=0;startedWithScreenOff=false;earlyAttempt=false;releasedDuringQuery=false;retryOnRelease=false;pressGeneration++;h.removeCallbacks(longPress);releaseWake();}
    private void fireVolume(String source,boolean beforeRelease){
        if(volumeFired||torchPending||!keyAllowed()||(beforeRelease&&earlyAttempt))return;
        earlyAttempt=beforeRelease;
        retryOnRelease=beforeRelease&&startedWithScreenOff&&fastMode();
        releasedDuringQuery=false;
        queryGeneration=pressGeneration;
        triggerSource=source;
        h.removeCallbacks(longPress);
        volumeStatus("已偵測"+(startedWithScreenOff?"熄屏":"亮屏")+"音量＋長按 3 秒／"+source);
        toggleShortcutTorch();
    }
    private void finishQuery(boolean success,String status){
        boolean same=queryGeneration==pressGeneration;
        boolean retry=same&&!success&&retryOnRelease&&releasedDuringQuery&&keyAllowed();
        if(same&&success)volumeFired=true;
        if(same&&success)retryOnRelease=false;
        endTorchQuery();
        volumeStatus(status);
        if(retry){
            retryOnRelease=false;releasedDuringQuery=false;
            fireVolume("放開補救",false);
        }
    }
    private void configureKeys(){
        AccessibilityServiceInfo info=getServiceInfo();if(info==null||prefs==null)return;
        int flags=info.flags;
        if(prefs.getBoolean("volume_shortcut",false)) flags|=AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        else{flags&=~AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;cancelVolume();}
        if(flags!=info.flags){info.flags=flags;setServiceInfo(info);}
    }
    @Override protected boolean onKeyEvent(KeyEvent event){
        if(event.getKeyCode()!=KeyEvent.KEYCODE_VOLUME_UP){
            if(event.getAction()==KeyEvent.ACTION_DOWN)cancelVolume();
            return false;
        }
        if(event.getAction()==KeyEvent.ACTION_UP){
            boolean valid=volumeHeld&&event.getDownTime()==volumeDownTime&&!event.isCanceled()&&event.getEventTime()-volumeDownTime>=3000&&keyAllowed();
            h.removeCallbacks(longPress);
            volumeHeld=false;
            if(valid&&!volumeFired){
                if(torchPending&&queryGeneration==pressGeneration&&retryOnRelease){releasedDuringQuery=true;return false;}
                if(!torchPending)fireVolume("放開事件",false);
            }
            if(!torchPending)releaseWake();
            return false;
        }
        if(!keyAllowed()){cancelVolume();return false;}
        if(event.getAction()==KeyEvent.ACTION_DOWN){
            if(event.getRepeatCount()==0){
                cancelVolume();volumeHeld=true;volumeDownTime=event.getDownTime();startedWithScreenOff=!pm.isInteractive();
                volumeStatus("已收到"+(startedWithScreenOff?"熄屏":"亮屏")+"音量＋按下");
                if(!startedWithScreenOff||fastMode()){if(startedWithScreenOff)acquireWake();h.postDelayed(longPress,3000);}
            }else if(volumeHeld&&event.getDownTime()==volumeDownTime&&event.getEventTime()-volumeDownTime>=3000){
                fireVolume("長按重複事件",true);
            }
        }
        return false;
    }
    private void toggleShortcutTorch(){
        if(torchPending)return;
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){finishQuery(false,"請先授予相機權限");return;}
        try{
            shortcutCamera=getSystemService(CameraManager.class);
            if(shortcutCameraId==null)for(String id:shortcutCamera.getCameraIdList()){
                CameraCharacteristics c=shortcutCamera.getCameraCharacteristics(id);
                if(Boolean.TRUE.equals(c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))&&Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(c.get(CameraCharacteristics.LENS_FACING))){shortcutCameraId=id;break;}
            }
            if(shortcutCameraId==null){finishQuery(false,"找不到閃光燈");return;}
            torchPending=true;
            shortcutCamera.registerTorchCallback(shortcutCallback,h);torchRegistered=true;
            h.postDelayed(torchTimeout,2500);
        }catch(Exception e){finishQuery(false,"無法啟動："+e.getClass().getSimpleName());}
    }
    private void endTorchQuery(){
        torchPending=false;h.removeCallbacks(torchTimeout);
        if(torchRegistered){try{shortcutCamera.unregisterTorchCallback(shortcutCallback);}catch(Exception ignored){}torchRegistered=false;}
        releaseWake();
    }
    private int lastSize=-1,lastX=-1,lastY=-1,lastWidth=-1,lastHeight=-1;
    private final Runnable tick=new Runnable(){public void run(){refresh();if(pm!=null&&pm.isInteractive())h.postDelayed(this,kg!=null&&kg.isKeyguardLocked()?500:1500);}};
    private final BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
        String a=i.getAction();
        if(Intent.ACTION_SCREEN_OFF.equals(a)){cancelVolume();credentialScreen=false;hide();h.removeCallbacks(tick);}
        else {if(Intent.ACTION_USER_PRESENT.equals(a))cancelVolume();credentialScreen=false;kick();}
    }};
    private final SharedPreferences.OnSharedPreferenceChangeListener listener=(p,k)->{if("volume_shortcut".equals(k)||"volume_screen_off".equals(k)||"volume_off_fast".equals(k)){cancelVolume();configureKeys();}if(!"volume_status".equals(k))kick();};
    @Override protected void onServiceConnected(){
        super.onServiceConnected();wm=getSystemService(WindowManager.class);kg=getSystemService(KeyguardManager.class);pm=getSystemService(PowerManager.class);prefs=getSharedPreferences("lock_icon",MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(listener);configureKeys();
        IntentFilter f=new IntentFilter();f.addAction(Intent.ACTION_SCREEN_ON);f.addAction(Intent.ACTION_SCREEN_OFF);f.addAction(Intent.ACTION_USER_PRESENT);f.addAction(Intent.ACTION_CONFIGURATION_CHANGED);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(receiver,f);registered=true;kick();
    }
    private void kick(){h.removeCallbacks(tick);h.post(tick);}
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        if(event!=null&&event.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED){
            // Only System UI window class metadata; no node tree, text, or gestures.
            String name=String.valueOf(event.getClassName()).toLowerCase(java.util.Locale.ROOT);
            if(name.contains("bouncer")||name.contains("keyguardpin")||name.contains("keyguardpassword")||name.contains("keyguardpattern")||name.contains("emergency"))credentialScreen=true;
            else if(name.contains("notificationpanel")||name.contains("keyguardstatus")||name.contains("keyguardbottomarea"))credentialScreen=false;
        }
        kick();
    }
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);kick();}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void refresh(){
        if(wm==null||kg==null||pm==null||prefs==null||!prefs.getBoolean("enabled",false)||!pm.isInteractive()||!kg.isKeyguardLocked()||credentialScreen){hide();return;}
        try {
            android.graphics.Rect bounds=Build.VERSION.SDK_INT>=30?wm.getCurrentWindowMetrics().getBounds():new android.graphics.Rect(0,0,getResources().getDisplayMetrics().widthPixels,getResources().getDisplayMetrics().heightPixels);
            boolean inner=bounds.width()/getResources().getDisplayMetrics().density>=600;
            String p=inner?"in_":"out_";int size=dp(prefs.getInt(p+"size",inner?68:60)), x=dp(prefs.getInt(p+"x",inner?45:24)), y=dp(prefs.getInt(p+"y",inner?40:32));
            if(icon!=null&&size==lastSize&&x==lastX&&y==lastY&&bounds.width()==lastWidth&&bounds.height()==lastHeight)return;
            WindowManager.LayoutParams lp=new WindowManager.LayoutParams(size,size,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
            lp.gravity=Gravity.BOTTOM|Gravity.LEFT;lp.x=x;lp.y=y;
            if(Build.VERSION.SDK_INT>=30)lp.setFitInsetsTypes(0);
            if(icon==null){ImageView v=new ImageView(this);v.setImageResource(R.drawable.ic_torch);v.setScaleType(ImageView.ScaleType.FIT_CENTER);v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);wm.addView(v,lp);icon=v;}
            else wm.updateViewLayout(icon,lp);
            lastSize=size;lastX=x;lastY=y;lastWidth=bounds.width();lastHeight=bounds.height();
        } catch(RuntimeException e){hide();}
    }
    private void hide(){if(icon!=null){try{wm.removeViewImmediate(icon);}catch(RuntimeException ignored){}icon=null;}}
    @Override public void onInterrupt(){cancelVolume();endTorchQuery();hide();}
    @Override public boolean onUnbind(Intent i){cleanup();return super.onUnbind(i);}
    private void cleanup(){cancelVolume();endTorchQuery();if(torchOwned&&shortcutCamera!=null&&shortcutCameraId!=null){try{shortcutCamera.setTorchMode(shortcutCameraId,false);}catch(Exception ignored){}torchOwned=false;}h.removeCallbacksAndMessages(null);hide();if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(listener);if(registered){unregisterReceiver(receiver);registered=false;}}
    @Override public void onDestroy(){cleanup();super.onDestroy();}
}