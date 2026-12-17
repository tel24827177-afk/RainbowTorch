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
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        prefs=getSharedPreferences("lock_icon",MODE_PRIVATE);
        ScrollView scroll=new ScrollView(this);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(20),dp(38),dp(20),dp(24));scroll.addView(root);setContentView(scroll);
        TextView title=new TextView(this);title.setText("七彩手電筒 • TEST02");title.setTextSize(24);title.setTextColor(Color.rgb(41,47,77));root.addView(title);
        TextView info=new TextView(this);info.setText("先在三星鎖屏設定左下角為原廠手電筒。這個功能只覆蓋圖示，不控制觸控、不解鎖、不讀取畫面內容。\n\n若無障礙服務被系統限制，請保持原廠圖示使用。");info.setTextSize(15);info.setPadding(0,dp(12),0,dp(12));root.addView(info);
        Switch sw=new Switch(this);sw.setText("啟用鎖屏七彩圖示");sw.setChecked(prefs.getBoolean("enabled",false));root.addView(sw);sw.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean("enabled",on).apply());
        Button access=new Button(this);access.setText("開啟無障礙服務設定");access.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));root.addView(access);
        TextView hint=new TextView(this);hint.setText("外螢幕與內螢幕分別校正（單位 dp）");hint.setPadding(0,dp(12),0,dp(8));root.addView(hint);
        RadioGroup rg=new RadioGroup(this);rg.setOrientation(RadioGroup.HORIZONTAL);RadioButton outer=new RadioButton(this);outer.setText("外螢幕");outer.setId(View.generateViewId());rg.addView(outer);RadioButton in=new RadioButton(this);in.setText("內螢幕");in.setId(View.generateViewId());rg.addView(in);root.addView(rg);
        controls=new LinearLayout(this);controls.setOrientation(LinearLayout.VERTICAL);root.addView(controls);
        inner=getResources().getConfiguration().screenWidthDp>=600;rg.check(inner?in.getId():outer.getId());rg.setOnCheckedChangeListener((g,id)->{inner=id==in.getId();populate();});populate();
        Button reset=new Button(this);reset.setText("恢復目前螢幕預設");reset.setOnClickListener(v->{String p=inner?"in_":"out_";prefs.edit().remove(p+"size").remove(p+"x").remove(p+"y").apply();populate();});root.addView(reset);
        TextView end=new TextView(this);end.setText("調整後鎖屏、再亮屏確認圖示。若圖示擋住其他畫面或原廠快捷功能失效，請關閉此開關或停用無障礙服務。");end.setPadding(0,dp(12),0,0);root.addView(end);
    }
    private void populate(){controls.removeAllViews();String p=inner?"in_":"out_";slider("圖示大小",p+"size",36,100,56);slider("距左側",p+"x",0,240,26);slider("距底部",p+"y",0,240,27);}
    private void slider(String label,String key,int min,int max,int def){
        TextView t=new TextView(this);SeekBar s=new SeekBar(this);s.setMax(max-min);int val=prefs.getInt(key,def);t.setText(label+"： "+val+" dp");s.setProgress(val-min);controls.addView(t);controls.addView(s);s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int v,boolean user){t.setText(label+"： "+(v+min)+" dp");if(user)prefs.edit().putInt(key,v+min).apply();}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
    }
}