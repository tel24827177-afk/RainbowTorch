package tw.rainbow.torch;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.hardware.camera2.*;
import android.os.*;
import android.widget.Toast;
public class TorchService extends Service {
    static final String TOGGLE="tw.rainbow.torch.TOGGLE", OFF="tw.rainbow.torch.OFF";
    private final Handler h=new Handler(Looper.getMainLooper());
    private CameraManager manager;
    private String cameraId;
    private boolean pending, registered, ownsTorch;
    private final Runnable timeout=()->fail("無法取得手電筒狀態");
    private final CameraManager.TorchCallback callback=new CameraManager.TorchCallback(){
        @Override public void onTorchModeChanged(String id,boolean enabled){
            if(!id.equals(cameraId))return;
            if(pending){ pending=false; h.removeCallbacks(timeout); setTorch(!enabled); }
            else if(!enabled && ownsTorch){ ownsTorch=false; stopSelf(); }
        }
        @Override public void onTorchModeUnavailable(String id){
            if(id.equals(cameraId)) fail("閃光燈目前無法使用");
        }
    };
    @Override public void onCreate(){super.onCreate(); manager=getSystemService(CameraManager.class);}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null){stopSelf();return START_NOT_STICKY;}
        try{
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("torch","手電筒控制",NotificationManager.IMPORTANCE_LOW));
            PendingIntent off=PendingIntent.getService(this,1,new Intent(this,TorchService.class).setAction(OFF),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            Notification n=new Notification.Builder(this,"torch").setSmallIcon(android.R.drawable.ic_menu_camera).setContentTitle("七彩手電筒").setContentText("點選關閉即可熄燈").setOngoing(true).addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"關閉",off).build()).build();
            if(Build.VERSION.SDK_INT>=29)startForeground(1,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA);else startForeground(1,n);
            if(cameraId==null){ for(String id:manager.getCameraIdList()){
                CameraCharacteristics c=manager.getCameraCharacteristics(id);
                if(Boolean.TRUE.equals(c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE)) && Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(c.get(CameraCharacteristics.LENS_FACING))){cameraId=id;break;}
            }}
            if(cameraId==null){fail("未找到可使用的閃光燈");return START_NOT_STICKY;}
            if(OFF.equals(intent.getAction())){setTorch(false);return START_NOT_STICKY;}
            if(registered){manager.unregisterTorchCallback(callback);registered=false;}
            pending=true; h.removeCallbacks(timeout);h.postDelayed(timeout,2500);
            manager.registerTorchCallback(callback,h);registered=true;
        }catch(Exception e){fail("系統限制或相機使用中，無法控制閃光燈");}
        return START_NOT_STICKY;
    }
    private void setTorch(boolean on){try{manager.setTorchMode(cameraId,on);ownsTorch=on;if(!on)stopSelf();}catch(Exception e){fail("無法切換手電筒");}}
    private void fail(String message){pending=false;h.removeCallbacks(timeout);Toast.makeText(this,message,Toast.LENGTH_SHORT).show();stopSelf();}
    @Override public void onDestroy(){h.removeCallbacksAndMessages(null);if(registered)manager.unregisterTorchCallback(callback);if(ownsTorch&&cameraId!=null){try{manager.setTorchMode(cameraId,false);}catch(Exception ignored){}}stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}
}