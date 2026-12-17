package tw.rainbow.torch;

import android.app.Activity;
import android.content.*;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public class OverlaySettingsActivity extends Activity {
    private SharedPreferences prefs;
    private boolean inner;
    private LinearLayout controls;
    private TextView keyStatus;
    private Switch keySwitch;
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        prefs=getSharedPreferences("lock_icon",MODE_PRIVATE);
        ScrollView scroll=new ScrollView(this);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(20),dp(38),dp(20),dp(24));scroll.addView(root);setContentView(scroll);
        TextView title=new TextView(this);title.setText("七彩手電筒 • TEST09");title.setTextSize(24);title.setTextColor(Color.rgb(41,47,77));root.addView(title);
        TextView info=new TextView(this);info.setText("鎖屏左下角請選三星原廠手電筒。七彩圖示只改外觀，滑動由原廠處理，不需解鎖。");info.setTextSize(15);info.setPadding(0,dp(12),0,dp(12));root.addView(info);
        Switch sw=new Switch(this);sw.setText("顯示鎖屏七彩手電筒圖示");sw.setChecked(prefs.getBoolean("enabled",false));root.addView(sw);sw.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean("enabled",on).apply());
        TextView overlayHint=new TextView(this);overlayHint.setText("開啟：顯示七彩圖示；關閉：恢復三星原廠白色圖示。與音量鍵控制互相獨立。");overlayHint.setPadding(0,dp(6),0,dp(8));root.addView(overlayHint);
        Button access=new Button(this);access.setText("開啟無障礙服務設定");access.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));root.addView(access);
        keySwitch=new Switch(this);keySwitch.setText("啟用 APK 音量＋長按 3 秒控制");keySwitch.setChecked(prefs.getBoolean("volume_shortcut",false));root.addView(keySwitch);
        keySwitch.setOnCheckedChangeListener((v,on)->{
            if(on && checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
                requestPermissions(new String[]{android.Manifest.permission.CAMERA},41);
            }else prefs.edit().putBoolean("volume_shortcut",on).apply();
        });
        Switch offSwitch=new Switch(this);offSwitch.setText("允許完全熄屏時長按音量＋");offSwitch.setChecked(prefs.getBoolean("volume_screen_off",false));root.addView(offSwitch);
        offSwitch.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean("volume_screen_off",on).apply());
        Switch hybridSwitch=new Switch(this);hybridSwitch.setText("混合控制：亮屏交給三星日常行程＋");hybridSwitch.setChecked(prefs.getBoolean("volume_hybrid",true));root.addView(hybridSwitch);
        hybridSwitch.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean("volume_hybrid",on).apply());
        TextView hybridHint=new TextView(this);hybridHint.setText("開啟混合控制時，APK 僅在完全熄屏且已鎖定時處理音量＋。亮屏由您已設定的三星日常行程處理。關閉混合控制可恢復 TEST05 的原始按鍵邏輯；此時請先暫停三星手電筒日常行程，避免重複觸發。");hybridHint.setPadding(0,dp(6),0,dp(8));root.addView(hybridHint);
        Button clearStatus=new Button(this);clearStatus.setText("重設按鍵測試紀錄");clearStatus.setOnClickListener(v->{prefs.edit().remove("volume_status").apply();updateStatus();});root.addView(clearStatus);
        TextView keyHint=new TextView(this);keyHint.setText("熄屏控制沿用 TEST05 原始方式：長按音量＋ 3 秒後放開。開啟音量鍵及熄屏兩個開關即可測試。若完全熄屏無反應，先停用三星手電筒日常行程，再關閉混合控制，以原始模式比較。音量仍由系統處理。");keyHint.setPadding(0,dp(8),0,dp(8));root.addView(keyHint);
        keyStatus=new TextView(this);root.addView(keyStatus);
        TextView hint=new TextView(this);hint.setText("外螢幕與內螢幕分別校正（單位 dp）");hint.setPadding(0,dp(12),0,dp(8));root.addView(hint);
        RadioGroup rg=new RadioGroup(this);rg.setOrientation(RadioGroup.HORIZONTAL);RadioButton outer=new RadioButton(this);outer.setText("外螢幕");outer.setId(View.generateViewId());rg.addView(outer);RadioButton in=new RadioButton(this);in.setText("內螢幕");in.setId(View.generateViewId());rg.addView(in);root.addView(rg);
        controls=new LinearLayout(this);controls.setOrientation(LinearLayout.VERTICAL);root.addView(controls);
        inner=getResources().getConfiguration().screenWidthDp>=600;rg.check(inner?in.getId():outer.getId());rg.setOnCheckedChangeListener((g,id)->{inner=id==in.getId();populate();});populate();
        Button reset=new Button(this);reset.setText("恢復目前螢幕預設");reset.setOnClickListener(v->{String p=inner?"in_":"out_";prefs.edit().remove(p+"size").remove(p+"x").remove(p+"y").apply();populate();});root.addView(reset);
        TextView end=new TextView(this);end.setText("調整後鎖屏、再亮屏確認圖示。若圖示擋住其他畫面或原廠快捷功能失效，請關閉此開關或停用無障礙服務。");end.setPadding(0,dp(12),0,0);root.addView(end);
    }
    private void updateStatus(){if(keyStatus!=null)keyStatus.setText("最近按鍵測試："+prefs.getString("volume_status","尚未測試"));}
    @Override protected void onResume(){super.onResume();updateStatus();}
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results){
        super.onRequestPermissionsResult(requestCode,permissions,results);
        if(requestCode==41){boolean granted=checkSelfPermission(android.Manifest.permission.CAMERA)==android.content.pm.PackageManager.PERMISSION_GRANTED;prefs.edit().putBoolean("volume_shortcut",granted).apply();if(!granted)keySwitch.setChecked(false);}
    }
    private void populate(){controls.removeAllViews();String p=inner?"in_":"out_";slider("圖示大小",p+"size",36,100,inner?68:60);slider("距左側",p+"x",0,240,inner?45:24);slider("距底部",p+"y",0,240,inner?40:32);}
    private void slider(String label,String key,int min,int max,int def){
        TextView t=new TextView(this);SeekBar s=new SeekBar(this);s.setMax(max-min);int val=prefs.getInt(key,def);t.setText(label+"： "+val+" dp");s.setProgress(val-min);controls.addView(t);controls.addView(s);s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int v,boolean user){t.setText(label+"： "+(v+min)+" dp");if(user)prefs.edit().putInt(key,v+min).apply();}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
    }
}