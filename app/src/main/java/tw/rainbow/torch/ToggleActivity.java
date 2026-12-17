package tw.rainbow.torch;
import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Build;
import android.widget.Toast;
public class ToggleActivity extends Activity {
    private boolean started;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setShowWhenLocked(true);
    }
    @Override public void onPostResume() {
        super.onPostResume();
        if (started) return;
        started = true;
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
        } else if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !getPreferences(0).getBoolean("asked", false)) {
            getPreferences(0).edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},2);
        } else toggle();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(code,permissions,results);
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this,"需允許相機權限以控制閃光燈",Toast.LENGTH_SHORT).show(); finish(); return;
        }
        if(code==1 && Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
            getPreferences(0).edit().putBoolean("asked",true).apply(); requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},2);
        } else toggle();
    }
    private void toggle() {
        try { startForegroundService(new Intent(this,TorchService.class).setAction(TorchService.TOGGLE));
            new android.os.Handler(getMainLooper()).postDelayed(this::finish,650);
        } catch (RuntimeException e) { Toast.makeText(this,"系統限制，無法啟動手電筒",Toast.LENGTH_SHORT).show(); finish(); }
    }
}