package tw.rainbow.torch;

import android.accessibilityservice.AccessibilityService;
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
    private int lastSize=-1,lastX=-1,lastY=-1,lastWidth=-1,lastHeight=-1;
    private final Runnable tick=new Runnable(){public void run(){refresh();if(pm!=null&&pm.isInteractive())h.postDelayed(this,kg!=null&&kg.isKeyguardLocked()?500:1500);}};
    private final BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
        String a=i.getAction();
        if(Intent.ACTION_SCREEN_OFF.equals(a)){credentialScreen=false;hide();h.removeCallbacks(tick);}
        else {credentialScreen=false;kick();}
    }};
    private final SharedPreferences.OnSharedPreferenceChangeListener listener=(p,k)->kick();
    @Override protected void onServiceConnected(){
        super.onServiceConnected();wm=getSystemService(WindowManager.class);kg=getSystemService(KeyguardManager.class);pm=getSystemService(PowerManager.class);prefs=getSharedPreferences("lock_icon",MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(listener);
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
    private void cleanup(){h.removeCallbacksAndMessages(null);hide();if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(listener);if(registered){unregisterReceiver(receiver);registered=false;}}
    @Override public void onDestroy(){cleanup();super.onDestroy();}
}