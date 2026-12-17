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
    private int lastTraceRepeat=-1;
    private void trace(String msg){
        if(prefs==null)return;
        String old=prefs.getString("volume_trace","");
        String line=SystemClock.elapsedRealtime()+" ms | "+msg;
        String next=old.isEmpty()?line:old+"\n"+line;
        if(next.length()>3500){int cut=next.indexOf('\n',next.length()-3500);if(cut>=0)next=next.substring(cut+1);}
        prefs.edit().putString("volume_trace",next).apply();
    }
    private CameraManager shortcutCamera;
    private String shortcutCameraId;
    private final Runnable longPress=()->{
        if(volumeHeld&&!volumeFired&&!startedWithScreenOff&&keyAllowed()&&pm.isInteractive())fireVolume();
    };
    private final Runnable torchTimeout=()->{volumeStatus("無法取得閃光燈狀態");endTorchQuery();};
    private final CameraManager.TorchCallback shortcutCallback=new CameraManager.TorchCallback(){
        @Override public void onTorchModeChanged(String id,boolean enabled){
            if(!id.equals(shortcutCameraId))return;
            if(torchPending){
                torchPending=false;h.removeCallbacks(torchTimeout);
                try{
                    if(!keyAllowed()){volumeStatus("已離開鎖定畫面");return;}
                    shortcutCamera.setTorchMode(id,!enabled);
                    torchOwned=!enabled;
                    volumeStatus((pm.isInteractive()?"亮屏":"熄屏")+(enabled?"：已送出關燈指令":"：已送出亮燈指令"));
                }catch(Exception e){volumeStatus("亮燈受限："+e.getClass().getSimpleName());}
                finally{endTorchQuery();}
            }
        }
        @Override public void onTorchModeUnavailable(String id){
            if(id.equals(shortcutCameraId)&&torchPending){volumeStatus("閃光燈不可用，可能正在使用相機");endTorchQuery();}
        }
    };
    private boolean keyAllowed(){return prefs!=null&&prefs.getBoolean("volume_shortcut",false)&&kg!=null&&kg.isKeyguardLocked()&&pm!=null&&(pm.isInteractive()||prefs.getBoolean("volume_screen_off",false))&&!credentialScreen;}
    private void volumeStatus(String text){if(prefs!=null){prefs.edit().putString("volume_status",text).apply();trace(text);}}
    private void cancelVolume(){volumeHeld=false;volumeFired=false;volumeDownTime=0;startedWithScreenOff=false;h.removeCallbacks(longPress);}
    private void fireVolume(){
        if(volumeFired||!keyAllowed())return;
        volumeFired=true;h.removeCallbacks(longPress);
        volumeStatus("已偵測"+(startedWithScreenOff?"熄屏":"亮屏")+"音量＋長按 3 秒");
        toggleShortcutTorch();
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
        if(prefs!=null&&prefs.getBoolean("volume_shortcut",false)&&pm!=null&&kg!=null&&(kg.isKeyguardLocked()||volumeHeld)){
            int repeat=event.getRepeatCount();
            long held=event.getEventTime()-event.getDownTime();
            if(event.getAction()==KeyEvent.ACTION_UP||repeat==0||(held>=3000&&lastTraceRepeat<0)){
                trace((event.getAction()==KeyEvent.ACTION_UP?"UP":"DOWN")+" repeat="+repeat+" 持續="+held+"ms 到達延遲="+(SystemClock.uptimeMillis()-event.getEventTime())+"ms "+(pm.isInteractive()?"亮屏":"熄屏")+" allowed="+keyAllowed()+" canceled="+event.isCanceled());
                lastTraceRepeat=repeat==0?-1:repeat;
            }
        }
        if(event.getAction()==KeyEvent.ACTION_UP){
            if(volumeHeld&&event.getDownTime()==volumeDownTime&&!event.isCanceled()&&!volumeFired&&event.getEventTime()-volumeDownTime>=3000&&keyAllowed())fireVolume();
            cancelVolume();return false;
        }
        if(!keyAllowed()){cancelVolume();return false;}
        if(event.getAction()==KeyEvent.ACTION_DOWN){
            if(event.getRepeatCount()==0){
                cancelVolume();volumeHeld=true;volumeDownTime=event.getDownTime();startedWithScreenOff=!pm.isInteractive();
                volumeStatus("已收到"+(startedWithScreenOff?"熄屏":"亮屏")+"音量＋按下");
                if(!startedWithScreenOff)h.postDelayed(longPress,3000);
            }else if(volumeHeld&&event.getDownTime()==volumeDownTime&&event.getEventTime()-volumeDownTime>=3000){
                fireVolume();
            }
        }
        return false;
    }
    private void toggleShortcutTorch(){
        if(torchPending)return;
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){volumeStatus("請先授予相機權限");return;}
        try{
            shortcutCamera=getSystemService(CameraManager.class);
            if(shortcutCameraId==null)for(String id:shortcutCamera.getCameraIdList()){
                CameraCharacteristics c=shortcutCamera.getCameraCharacteristics(id);
                if(Boolean.TRUE.equals(c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))&&Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(c.get(CameraCharacteristics.LENS_FACING))){shortcutCameraId=id;break;}
            }
            if(shortcutCameraId==null){volumeStatus("找不到閃光燈");return;}
            torchPending=true;
            shortcutCamera.registerTorchCallback(shortcutCallback,h);torchRegistered=true;
            h.postDelayed(torchTimeout,2500);
        }catch(Exception e){volumeStatus("無法啟動："+e.getClass().getSimpleName());endTorchQuery();}
    }
    private void endTorchQuery(){
        torchPending=false;h.removeCallbacks(torchTimeout);
        if(torchRegistered){try{shortcutCamera.unregisterTorchCallback(shortcutCallback);}catch(Exception ignored){}torchRegistered=false;}
    }
    private int lastSize=-1,lastX=-1,lastY=-1,lastWidth=-1,lastHeight=-1;
    private final Runnable tick=new Runnable(){public void run(){refresh();if(pm!=null&&pm.isInteractive())h.postDelayed(this,kg!=null&&kg.isKeyguardLocked()?500:1500);}};
    private final BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
        String a=i.getAction();
        if(Intent.ACTION_SCREEN_OFF.equals(a)){cancelVolume();credentialScreen=false;hide();h.removeCallbacks(tick);}
        else {if(Intent.ACTION_USER_PRESENT.equals(a))cancelVolume();credentialScreen=false;kick();}
    }};
    private final SharedPreferences.OnSharedPreferenceChangeListener listener=(p,k)->{if("volume_shortcut".equals(k)||"volume_screen_off".equals(k)){cancelVolume();configureKeys();}if(!"volume_status".equals(k)&&!"volume_trace".equals(k))kick();};
    @Override protected void onServiceConnected(){
        super.onServiceConnected();wm=getSystemService(WindowManager.class);kg=getSystemService(KeyguardManager.class);pm=getSystemService(PowerManager.class);prefs=getSharedPreferences("lock_icon",MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(listener);configureKeys();trace("無障礙服務已連接；音量開關="+prefs.getBoolean("volume_shortcut",false)+" 熄屏開關="+prefs.getBoolean("volume_screen_off",false));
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
    @Override public void onInterrupt(){hide();}
    @Override public boolean onUnbind(Intent i){cleanup();return super.onUnbind(i);}
    private void cleanup(){cancelVolume();endTorchQuery();if(torchOwned&&shortcutCamera!=null&&shortcutCameraId!=null){try{shortcutCamera.setTorchMode(shortcutCameraId,false);}catch(Exception ignored){}torchOwned=false;}h.removeCallbacksAndMessages(null);hide();if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(listener);if(registered){unregisterReceiver(receiver);registered=false;}}
    @Override public void onDestroy(){cleanup();super.onDestroy();}
}