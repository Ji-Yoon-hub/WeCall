package local.wecall;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;
import static local.wecall.HomeViews.*;

public class Main extends PrivateActivity {
    static boolean visible;
    private SharedPreferences p;
    private LinearLayout page;
    private ScrollView scroll;
    private TextView status,names,safety,summary,external,manage,connection;
    private Hero hero;
    private boolean syncing,asking,resumeSetup;
    private final Map<String,Toggle> toggles=new LinkedHashMap<>();
    private final Runnable refresh=new Runnable() {
        public void run(){render(); status.postDelayed(this,850);}
    };
    private final SharedPreferences.OnSharedPreferenceChangeListener change=(prefs,key)->render();
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable rounded(int color,int radius){
        GradientDrawable s=new GradientDrawable();s.setCornerRadius(dp(radius));s.setColor(color);return s;
    }
    private LinearLayout row(boolean vertical) {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        if(!vertical)l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    private TextView label(String text,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setIncludeFontPadding(false);t.setLineSpacing(dp(2),1);return t;
    }
    private LinearLayout.LayoutParams fill(){return new LinearLayout.LayoutParams(0,-2,1);}
    private void add(View v,int top){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(top);page.addView(v,lp);
    }
    private LinearLayout section(String title){
        TextView caption=label(title,14,GRAY,true);caption.setPadding(dp(4),0,0,0);
        add(caption,18);
        LinearLayout box=row(true);box.setPadding(dp(14),dp(3),dp(14),dp(3));
        box.setBackground(rounded(Color.WHITE,20));add(box,8);
        return box;
    }
    private void line(LinearLayout box){
        View v=new View(this);v.setBackgroundColor(0xffeceef3);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(1));
        lp.leftMargin=dp(48);box.addView(v,lp);
    }
    private Toggle toggle(String key,String title){
        Toggle sw=new Toggle(this,key.equals("master"));sw.setContentDescription(title);
        sw.setOnCheckedChangeListener((v,on)->{
            if(syncing)return;
            if(key.equals("restricted") && on && contacts().isEmpty()){
                render();edit(true);return;
            }
            if(key.equals("float")){
                // Visibility never changes the call channels or pause state.
                p.edit().putBoolean("float",on).apply();
                render();
                if(on || Options.selected(p)!=0)prompt();
                return;
            }
            if(key.equals("bt_on")){
                if(on)bluetoothPermission(true);
                else p.edit().putBoolean("bt_on",false).apply();
                render();return;
            }
            switch(key){
                case "master":Options.change(p,Modes.BOTH,on);break;
                case "语音":Options.change(p,Modes.VOICE,on);break;
                case "视频":Options.change(p,Modes.VIDEO,on);break;
                default:p.edit().putBoolean(key,on).apply();
            }
            render();
            if(on && !key.equals("restricted"))prompt();
        });
        toggles.put(key,sw);return sw;
    }
    private TextView option(LinearLayout box,int icon,String key,String title,String hint){
        LinearLayout bar=row(false),words=row(true);
        bar.setMinimumHeight(dp(68));bar.setPadding(0,dp(9),0,dp(9));
        bar.addView(new Icon(this,icon),dp(36),dp(36));
        words.setPadding(dp(12),0,dp(5),0);
        words.addView(label(title,16,INK,true));
        TextView detail=label(hint,12,GRAY,false);
        detail.setPadding(0,dp(4),0,0);words.addView(detail);
        bar.addView(words,fill());
        Toggle sw=toggle(key,title);
        bar.addView(sw,dp(55),dp(48));
        bar.setOnClickListener(v->{if(sw.isEnabled())sw.performClick();});
        box.addView(bar);return detail;
    }
    private Set<String> contacts(){return new TreeSet<>(p.getStringSet("names",Collections.emptySet()));}
    private final ArrayList<String> draft=new ArrayList<>();
    private Sheet dialog;
    private LinearLayout list;
    private TextView total;
    private boolean editingEnabled;
    private void edit(boolean enable) {
        editingEnabled=enable;
        draft.clear(); draft.addAll(contacts());
        Sheet d=new Sheet(this,"接听名单","使用微信来电时的完整显示名。同名账号无法区分，姓名隐藏时会跳过。");
        dialog=d;
        total=d.text("",13,PINK,true);d.body.addView(total);
        pageIndex=0;
        list=d.group(true);
        LinearLayout add=d.group(false);add.setPadding(0,dp(12),0,0);
        add.addView(d.button("＋  手动添加",PINK,0xfff3eaf0,()->editName(-1,"")),fill());
        d.gap(add);
        add.addView(d.button("通讯录多选",PINK,0xfff3eaf0,this::chooseMany),fill());
        d.body.addView(add);
        d.body.addView(list);
        d.action("取消",false,d::dismiss);
        d.action("保存名单",true,()->{
            boolean empty=draft.isEmpty();
            boolean wasLimited=p.getBoolean("restricted",false);
            SharedPreferences.Editor changes=p.edit().putStringSet("names",new LinkedHashSet<>(draft))
                    .putBoolean("restricted",enable && !empty);
            if(Modes.pauseAfterListSave(wasLimited,draft.size()))changes.putBoolean("paused",true);
            changes.apply();
            d.dismiss();
        });
        d.setOnDismissListener(x->{dialog=null;draft.clear();render();});
        renderList();d.show();
    }
    private int pageIndex;
    private void chooseMany(){
        if(checkSelfPermission(android.Manifest.permission.READ_CONTACTS)==0){
            ContactPicker.open(this,dialog,draft,()->{pageIndex=(draft.size()-1)/25;renderList();});
        }else{
            askPermission(android.Manifest.permission.READ_CONTACTS,40);
        }
    }
    private void renderList(){
        Sheet d=dialog;
        list.removeAllViews();
        total.setText(draft.isEmpty()?(p.getBoolean("restricted",false)?
                "名单已空。保存将关闭名单限制并暂停接听。":"名单为空，保存后不启用名单限制。"):"共 "+draft.size()+" 位联系人");
        int last=(draft.size()-1)/25;
        pageIndex=Math.min(pageIndex,last);
        if(last>0){
            LinearLayout nav=d.item(list);
            if(pageIndex>0)nav.addView(d.button("上一页",PINK,0xfff1e6ed,()->{pageIndex--;renderList();}));
            d.itemLabel(nav,(pageIndex+1)+" / "+(last+1)).setGravity(Gravity.CENTER);
            if(pageIndex<last)nav.addView(d.button("下一页",PINK,0xfff1e6ed,()->{pageIndex++;renderList();}));
        }
        for(int i=pageIndex*25;i<Math.min(draft.size(),(pageIndex+1)*25);i++){
            int index=i;
            LinearLayout item=d.item(list);
            d.itemLabel(item,draft.get(i));
            item.addView(d.button("编辑",PINK,0xfff1e6ed,()->editName(index,draft.get(index))));
            d.gap(item);
            item.addView(d.button("删除",0xffae3144,0xffffe6ec,()->{draft.remove(index);renderList();}));
        }
    }
    private void editName(int index,String initial){
        Sheet d=new Sheet(this,index<0?"添加联系人":"编辑联系人","请核对微信显示名，手机通讯录姓名可能不同。");
        EditText field=new EditText(this);field.setSingleLine(true);field.setHint("微信来电显示名");
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        field.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setText(initial);field.setSelection(initial.length());field.setTextSize(16);
        field.setBackground(rounded(0xfff4f5f8,12));field.setPadding(dp(14),dp(14),dp(14),dp(14));
        d.body.addView(field);d.action("取消",false,d::dismiss);
        d.action(index<0?"添加":"确定",true,()->{
            String name=field.getText().toString().trim();
            if(name.isEmpty()){field.setError("请输入显示名");return;}
            if(draft.contains(name) && draft.indexOf(name)!=index){field.setError("已在名单中");return;}
            if(index<0){draft.add(name);pageIndex=(draft.size()-1)/25;}else draft.set(index,name);
            renderList();d.dismiss();
        });
        d.show();field.requestFocus();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==39 && result==RESULT_OK){bluetoothPermission(true);return;}
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        if(dialog!=null){
            state.putBoolean("editingEnabled",editingEnabled);
            state.putStringArrayList("draft",new ArrayList<>(draft));
        }
    }
    private TextView btInfo,btManage,autoManage;
    private boolean configureAfter;
    private void bluetoothPermission(boolean setup){
        if(!BluetoothPlan.granted(this)){
            configureAfter=setup;
            if(p.getBoolean("bt_asked",false)&&!shouldShowRequestPermissionRationale("android.permission.BLUETOOTH_CONNECT")){
                launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));return;
            }
            p.edit().putBoolean("bt_asked",true).apply();
            askPermission("android.permission.BLUETOOTH_CONNECT",38);
        }else if(setup)configure();else launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
    }
    private void configure(){
        android.bluetooth.BluetoothAdapter a=getSystemService(android.bluetooth.BluetoothManager.class).getAdapter();
        if(a==null)return;
        if(!a.isEnabled()){
            startActivityForResult(new Intent(android.bluetooth.BluetoothAdapter.ACTION_REQUEST_ENABLE),39);return;
        }
        Sheet d=new Sheet(this,"蓝牙自动连接","每天重复，可跨午夜。请保持系统蓝牙开启。结束时恢复原连接。系统限制时需解锁后操作。");
        ArrayList<String> slots=new ArrayList<>(p.getStringSet("bt_slots",Collections.emptySet()));
        String[] mac={p.getString("bt_mac","")},title={p.getString("bt_name","选择已配对设备")};
        TextView pick=d.button(title[0]+"  ›",PINK,0xfff3eaf0,()->{});
        pick.setOnClickListener(v->{
            Sheet choices=new Sheet(this,"选择蓝牙设备","请选择已配对的蓝牙音频设备");
            for(android.bluetooth.BluetoothDevice device:a.getBondedDevices()){
                String addr=device.getAddress(),name=BluetoothPlan.name(device);
                if(name==null)continue;
                choices.body.addView(choices.button(name+"  ·  "+addr.substring(addr.length()-5),INK,0xfff2f4f8,()->{
                    mac[0]=addr;title[0]=name;pick.setText(name+"  ›");choices.dismiss();
                }));choices.body.addView(new View(this),1,dp(6));
            }
            choices.action("取消",false,choices::dismiss);
            choices.action("蓝牙设置",true,()->launch(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
            choices.show();
        });
        d.body.addView(pick);
        LinearLayout rows=row(true);d.body.addView(rows);
        d.action("取消",false,d::dismiss);
        TextView save=d.action("保存",true,()->{
            int result=Modes.scheduleSave(slots.size(),!mac[0].isEmpty());
            if(result==Modes.NEED_DEVICE){d.warn("请选择蓝牙设备");return;}
            boolean enabled=result==Modes.ENABLE_PLAN;
            SharedPreferences.Editor changes=p.edit()
                    .putStringSet("bt_slots",new HashSet<>(slots))
                    .putBoolean("bt_on",enabled).remove("bt_status");
            if(enabled)changes.putString("bt_mac",mac[0]).putString("bt_name",title[0])
                    .putString("bt_status","等待执行");
            changes.apply();
            d.dismiss();render();
            if(enabled && !Quick.connected)permission(0);
        });
        Runnable draw=new Runnable(){
            public void run(){
                rows.removeAllViews();
                save.setText(slots.isEmpty()?"保存":"保存并开启");
                if(slots.isEmpty()){
                    TextView empty=d.text("暂无时段，保存后将关闭蓝牙自动连接。",13,GRAY,false);
                    empty.setPadding(0,dp(12),0,dp(4));rows.addView(empty);
                }
                slots.sort(Comparator.comparingInt(s->Integer.parseInt(s.split("-")[0])));
                for(String slot:new ArrayList<>(slots)){
                    String[] parts=slot.split("-");
                    int from=Integer.parseInt(parts[0]),to=Integer.parseInt(parts[1]);
                    LinearLayout r=d.item(rows);
                    String range=Times.fmt(from)+" – "+Times.fmt(to)+(to<from?" 次日":"");
                    r.addView(d.button(range,PINK,0xfff3eaf0,()->chooseTime(slots,slot,from,to,this)),fill());
                    d.gap(r);r.addView(d.button("删除",0xffae3144,0xffffe6ec,()->{slots.remove(slot);run();}));
                }
            }
        };
        draw.run();
        d.body.addView(new View(this),1,dp(9));d.body.addView(d.button("＋  添加时段",PINK,0xfff3eaf0,()->chooseTime(slots,null,480,540,draw)));
        d.show();
    }
    private void configureAuto(){
        Sheet d=new Sheet(this,"自动接听时段","时段内自动接听，时段外自动暂停。系统回收应用后由闹钟恢复。强制停止或关闭无障碍服务时无法绕过系统限制。");
        ArrayList<String> slots=new ArrayList<>(p.getStringSet("auto_slots",Collections.emptySet())); LinearLayout rows=d.group(true);d.body.addView(rows);
        Runnable[] draw={null}; draw[0]=()->{rows.removeAllViews();for(String slot:new ArrayList<>(slots)){String[]q=slot.split("-");LinearLayout r=d.item(rows);r.addView(d.text(Times.fmt(Integer.parseInt(q[0]))+" – "+Times.fmt(Integer.parseInt(q[1])),15,INK,true),fill());r.addView(d.button("删除",0xffae3144,0xffffe6ec,()->{slots.remove(slot);draw[0].run();}));}if(slots.isEmpty())rows.addView(d.text("暂无时段",13,GRAY,false));};draw[0].run();d.body.addView(d.button("＋ 添加时段",PINK,0xfff3eaf0,()->chooseTime(slots,null,480,540,draw[0])));d.action("取消",false,d::dismiss);d.action("保存",true,()->{p.edit().putStringSet("auto_slots",new HashSet<>(slots)).putBoolean("auto_slots_on",!slots.isEmpty()).apply();AutoAnswerPlan.schedule(this);d.dismiss();render();});d.show();
    }
    private void chooseTime(List<String> slots,String old,int from,int to,Runnable draw){
        Sheet d=new Sheet(this,"选择开始时间","第 1 步，共 2 步。到点后尝试连接蓝牙设备。");
        TimePicker start=clockPicker(d,from);
        d.action("取消",false,d::dismiss);
        d.action("下一步",true,()->{
            start.clearFocus();
            int a=start.getHour()*60+start.getMinute();
            d.dismiss();
            Sheet end=new Sheet(this,"选择结束时间","第 2 步，共 2 步。开始时间为 "+Times.fmt(a)+"，结束时间早于开始时间时按次日计算。");
            TimePicker finish=clockPicker(end,to);
            end.action("上一步",false,()->{
                finish.clearFocus();end.dismiss();
                chooseTime(slots,old,a,finish.getHour()*60+finish.getMinute(),draw);
            });
            end.action("完成",true,()->{
                finish.clearFocus();
                int b=finish.getHour()*60+finish.getMinute();
                if(a==b){end.warn("开始和结束时间不能相同");return;}
                slots.remove(old);
                String slot=a+"-"+b;
                if(!slots.contains(slot))slots.add(slot);
                end.dismiss();draw.run();
            });
            end.show();
        });
        d.show();
    }
    private TimePicker clockPicker(Sheet sheet,int minute){
        TimePicker picker=new TimePicker(this);
        picker.setIs24HourView(true);
        picker.setHour(minute/60);picker.setMinute(minute%60);
        sheet.body.addView(picker,-1,-2);
        return picker;
    }
    private boolean xiaomi(){
        return "Xiaomi".equalsIgnoreCase(Build.MANUFACTURER) || "Redmi".equalsIgnoreCase(Build.BRAND)
                || "POCO".equalsIgnoreCase(Build.BRAND);
    }
    private boolean notifications(){return getSystemService(NotificationManager.class).areNotificationsEnabled();}
    private void launch(Intent intent) {
        try {startActivity(intent);}
        catch(ActivityNotFoundException | SecurityException e) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
        }
    }
    private static final String SERVICE_HINT="请在「已下载应用」中选择「微信来电助手」";
    private void permission(int which) {
        if(which==0){
            resumeSetup=true;
            ComponentName service=new ComponentName(this,Listener.class);
            Intent details=new Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                    .setPackage("com.android.settings")
                    .putExtra(Intent.EXTRA_COMPONENT_NAME,service.flattenToString());
            try{
                startActivity(details);
            }catch(ActivityNotFoundException | SecurityException unavailable){
                Bundle args=new Bundle();
                args.putString(":settings:fragment_args_key",service.flattenToString());
                launch(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .putExtra(":settings:fragment_args_key",service.flattenToString())
                        .putExtra(":settings:show_fragment_args",args));
                Toast.makeText(this,xiaomi()?SERVICE_HINT:"请在已安装的服务中选择「微信来电助手」",Toast.LENGTH_LONG).show();
            }
        }
        else if(which==1) {
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0
                    && (!p.getBoolean("askedPost",false) || shouldShowRequestPermissionRationale("android.permission.POST_NOTIFICATIONS"))) {
                p.edit().putBoolean("askedPost",true).apply();
                askPermission("android.permission.POST_NOTIFICATIONS",19);
            } else launch(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
        } else {
            launch(new Intent("miui.intent.action.APP_PERM_EDITOR").setPackage("com.miui.securitycenter")
                    .putExtra("extra_pkgname",getPackageName()));
        }
    }
    private void batteryPolicy(){
        Uri app=Uri.fromParts("package",getPackageName(),null);
        if(xiaomi()){
            // MIUI exposes its per-app power policy separately from Android Doze.
            launch(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,app)
                    .setPackage("com.miui.securitycenter"));
        }else{
            launch(new Intent("android.settings.VIEW_ADVANCED_POWER_USAGE_DETAIL",app));
        }
    }
    private void permissions() {
        Sheet d=new Sheet(this,"权限管理","点击右侧状态即可管理对应权限。");
        List<String[]> rows=new ArrayList<>();
        rows.add(new String[]{"无障碍服务",Quick.connected?"已连接":"待开启",!Quick.connected && xiaomi()?SERVICE_HINT:"识别来电和操作接听按钮"});
        rows.add(new String[]{"运行通知",notifications()?"已允许":"未开启","显示接听状态和暂停按钮"});
        if(xiaomi())rows.add(new String[]{"后台弹出界面","去检查","允许从后台打开微信来电页"});
        final int batteryRow=rows.size();
        rows.add(new String[]{"省电策略","去设置",xiaomi()?
                "建议在「电量消耗」中选择「无限制」，避免锁屏后错过来电":
                "允许助手在后台运行，减少锁屏漏接"});
        rows.add(new String[]{"附近设备",BluetoothPlan.granted(this)?"已允许":"按需授权","仅用于选择和连接已配对设备"});
        for(int i=0;i<rows.size();i++){
            int id=i;String[] vals=rows.get(i);
            LinearLayout bar=d.item(d.body);
            LinearLayout content=row(true);bar.addView(content,fill());
            content.addView(d.text(vals[0],16,INK,true));
            TextView desc=d.text(vals[2],12,GRAY,false);desc.setPadding(0,dp(4),dp(5),0);content.addView(desc);
            TextView chip=d.button(vals[1]+"  ›",PINK,0xfff1e5ec,()->{
                d.dismiss();
                if(id==batteryRow)batteryPolicy();
                else if(id==rows.size()-1)bluetoothPermission(false);
                else permission(id);
            });
            chip.setMinHeight(dp(48));
            chip.setContentDescription(vals[0]+"，"+vals[1]+"，点击管理");
            bar.addView(chip);
            bar.setOnClickListener(v->chip.performClick());
        }
        d.action("关闭",true,d::dismiss);
        d.show();
    }
    private void prompt(){
        if(asking || isFinishing() || !hasWindowFocus()) return;
        int step=!Quick.connected ? 0 :
                !notifications() && !p.getBoolean("postHint",false) ? 1 :
                xiaomi() && !p.getBoolean("popupHint",false) ? 2 : -1;
        if(step<0)return;
        String[] titles={"启用无障碍服务","显示运行通知","允许后台弹出界面"};
        String[] notes={(xiaomi()?SERVICE_HINT+"。":"在无障碍设置中开启「微信来电助手」。")+"\n\n助手会识别微信来电、点击接听并显示悬浮开关。仅对已确认的来电窗口在内存中识别按钮，不保存画面。",
            "显示自动接听状态和暂停按钮。不授权也可以使用自动接听。",
            "请允许「微信来电助手」在后台弹出界面，以便从通知打开来电页。若已允许，可直接关闭提示。"};
        if(step==1)p.edit().putBoolean("postHint",true).apply();
        if(step==2)p.edit().putBoolean("popupHint",true).apply();
        asking=true;
        new AlertDialog.Builder(this).setTitle(titles[step]).setMessage(notes[step])
                .setNegativeButton("稍后",null).setPositiveButton("去设置",(d,i)->permission(step))
                .setOnDismissListener(d->asking=false).show();
    }
    private void render(){
        if(status==null || safety==null)return;
        syncing=true;
        int mode=Options.selected(p);
        boolean voice=(mode&Modes.VOICE)!=0,video=(mode&Modes.VIDEO)!=0;
        boolean restricted=p.getBoolean("restricted",false),online=Quick.connected;
        int count=p.getStringSet("names",Collections.emptySet()).size();
        boolean active=Monitor.enabled(p);
        toggles.get("master").setChecked(mode!=0);
        toggles.get("语音").setChecked(voice);
        toggles.get("视频").setChecked(video);
        Toggle speaker=toggles.get("speaker");
        speaker.setEnabled(voice);speaker.setAlpha(voice?1f:.55f);
        speaker.setChecked(voice && p.getBoolean("speaker",false));
        external.setText(voice?"连接蓝牙音频或耳机时不外放":"开启语音来电后可用");
        toggles.get("restricted").setChecked(restricted);
        boolean bt=p.getBoolean("bt_on",false);
        toggles.get("bt_on").setChecked(bt);
        autoManage.setText(p.getStringSet("auto_slots",Collections.emptySet()).isEmpty()?"添加接听时段   ›":"管理接听时段   ›");
        btInfo.setText(bt?(Quick.connected?p.getString("bt_status","等待执行"):"需要无障碍服务"):"按时段连接已配对设备");
        int size=p.getStringSet("bt_slots",Collections.emptySet()).size();
        btManage.setText(size==0?"选择设备和时段   ›":"管理设备和 "+size+" 个时段   ›");
        toggles.get("float").setChecked(p.getBoolean("float",true));
        names.setText(restricted?"仅自动接听名单中的 "+count+" 位联系人":"自动接听不限制来电人");
        manage.setText(count==0?"＋  添加联系人":"管理 "+count+" 位联系人   ›");
        connection.setText(online?"●  服务已连接":"○  服务未连接");
        connection.setTextColor(online?PINK:0xffa65e1d);
        status.setText(active?"自动接听已开启":mode==0?"自动接听已关闭":"等待服务授权");
        hero.active(active);
        String kind=mode==3?"语音和视频":voice?"仅语音":video?"仅视频":"未开启";
        summary.setText(!online?"打开无障碍服务后才能接听":mode==0?"打开总开关可恢复上次选择":
                kind+"   ·   "+(restricted?"指定 "+count+" 人":"不限来电人"));
        safety.setText(online?"权限管理  ›":"去授权  ›");
        syncing=false;
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        p=getSharedPreferences("options",MODE_PRIVATE);
        scroll=new ScrollView(this);scroll.setBackgroundColor(0xfff5f6fa);scroll.setVerticalScrollBarEnabled(false);
        scroll.setOnApplyWindowInsetsListener((v,in)->{
            v.setPadding(in.getSystemWindowInsetLeft(),in.getSystemWindowInsetTop(),
                    in.getSystemWindowInsetRight(),in.getSystemWindowInsetBottom());return in;});
        LinearLayout left=row(true),right=row(true);
        LinearLayout groups=row(false);
        LinearLayout root=new LinearLayout(this){
            boolean wasWide;
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                LayoutSpec spec=new LayoutSpec(MeasureSpec.getSize(widthSpec),
                        getResources().getDisplayMetrics().density,getResources().getConfiguration().fontScale);
                setPadding(spec.inset,dp(24),spec.inset,dp(96));
                groups.setOrientation(spec.wide?HORIZONTAL:VERTICAL);
                for(int i=0;i<2;i++){
                    LayoutParams lp=(LayoutParams)groups.getChildAt(i).getLayoutParams();
                    lp.width=spec.wide?0:LayoutParams.MATCH_PARENT;
                    lp.weight=spec.wide?1:0;
                    lp.leftMargin=i==1 && spec.wide?dp(22):0;
                }
                if(wasWide!=spec.wide)groups.forceLayout();
                wasWide=spec.wide;
                super.onMeasure(widthSpec,heightSpec);
            }
        };
        root.setOrientation(LinearLayout.VERTICAL);
        page=root;
        scroll.addView(root,-1,-2);
        groups.addView(left,-1,-2);groups.addView(right,-1,-2);
        LinearLayout head=row(false);
        ImageView icon=new ImageView(this);icon.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
        head.addView(icon,dp(56),dp(56));
        LinearLayout brand=row(true);brand.setPadding(dp(12),dp(5),dp(6),dp(5));
        TextView heading=label("微信来电助手",25,INK,true);
        heading.setMaxLines(1);
        heading.setAutoSizeTextTypeUniformWithConfiguration(18,27,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        brand.addView(heading,new LinearLayout.LayoutParams(-1,dp(45)));
        connection=label("",12,PINK,false);connection.setPadding(0,dp(3),0,0);
        head.addView(brand,fill());
        safety=label("",13,PINK,true);safety.setGravity(Gravity.CENTER);
        safety.setPadding(dp(12),0,dp(12),0);safety.setBackground(rounded(Color.WHITE,17));
        safety.setOnClickListener(v->{permissions();});
        page.addView(head);
        LinearLayout serviceRow=row(false);serviceRow.addView(connection,fill());
        serviceRow.addView(safety,-2,dp(44));add(serviceRow,8);
        hero=new Hero(this);hero.setPadding(dp(18),dp(18),dp(18),dp(18));
        LinearLayout heroRow=row(false);
        status=label("",18,Color.WHITE,true);heroRow.addView(status,fill());
        Toggle master=toggle("master","自动接听");heroRow.addView(master,dp(68),dp(48));
        hero.setOnClickListener(v->master.performClick());hero.addView(heroRow);
        summary=label("",14,0xfff3eff7,false);summary.setPadding(0,dp(6),0,dp(3));hero.addView(summary);
        add(hero,20);
        add(groups,0);page=left;
        LinearLayout types=section("接听方式");
        option(types,0,"语音","语音来电","自动接听微信语音");line(types);
        option(types,1,"视频","视频来电","接通后可能开启摄像头");line(types);
        external=option(types,2,"speaker","语音接听后外放","");
        page=right;
        LinearLayout more=section("接听范围与快捷操作");
        names=option(more,3,"restricted","仅指定联系人","");
        manage=label("",14,PINK,true);manage.setGravity(Gravity.CENTER_VERTICAL);
        manage.setMinimumHeight(dp(43));manage.setPadding(dp(48),0,0,dp(5));
        manage.setOnClickListener(v->edit(contacts().isEmpty() || p.getBoolean("restricted",false)));more.addView(manage);
        line(more);option(more,4,"float","显示悬浮按钮","关闭后只隐藏按钮，自动接听由首页总开关控制");
        LinearLayout auto=section("自动接听时段");
        option(auto,6,"auto_slots_on","定时自动接听","时段内自动接听，时段外自动暂停");
        autoManage=label("管理接听时段   ›",14,PINK,true);autoManage.setGravity(Gravity.CENTER_VERTICAL);autoManage.setMinHeight(dp(45));autoManage.setPadding(dp(48),0,0,dp(4));autoManage.setOnClickListener(v->configureAuto());auto.addView(autoManage);
        LinearLayout bt=section("蓝牙音频");
        btInfo=option(bt,5,"bt_on","自动连接蓝牙","");
        btManage=label("",14,PINK,true);btManage.setGravity(Gravity.CENTER_VERTICAL);
        btManage.setPadding(dp(48),0,0,dp(4));btManage.setMinHeight(dp(45));
        btManage.setOnClickListener(v->bluetoothPermission(true));bt.addView(btManage);
        page=root;
        TextView note=label("自动接听可能传出现场声音和画面。来电按钮只在手机内识别，不保存截图。",12,GRAY,false);
        note.setPadding(dp(6),0,dp(6),0);add(note,16);
        TextView about=label("关于我们    ›",15,INK,true);
        about.setBackground(rounded(Color.WHITE,18));about.setGravity(Gravity.CENTER);
        about.setMinimumHeight(dp(54));about.setOnClickListener(v->startActivity(new Intent(this,About.class)));
        add(about,16);
        setContentView(scroll);render();
        if(b!=null && b.containsKey("draft")){
            edit(b.getBoolean("editingEnabled",true));draft.clear();draft.addAll(b.getStringArrayList("draft"));renderList();
        }
        if(b==null && !p.getBoolean("intro",false)) {
            scroll.postDelayed(()->{
                if(!hasWindowFocus())return;
                p.edit().putBoolean("intro",true).apply();
                prompt();
            },500);
        }
    }
    @Override protected void onStart(){
        super.onStart();visible=true;Floating.homeVisible(true);
        p.registerOnSharedPreferenceChangeListener(change);
    }
    @Override protected void onStop(){
        visible=false;Floating.homeVisible(false);
        p.unregisterOnSharedPreferenceChangeListener(change);
        super.onStop();
    }
    protected void onResume(){
        super.onResume();Monitor.sync(this);refresh.run();
        if(resumeSetup) status.postDelayed(()->{
            resumeSetup=false;
            if(Quick.connected)prompt();
        },650);
    }
    public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==40 && dialog!=null){
            if(checkSelfPermission(android.Manifest.permission.READ_CONTACTS)==0)chooseMany();
            else if(results.length>0 && !shouldShowRequestPermissionRationale(android.Manifest.permission.READ_CONTACTS)){
                new AlertDialog.Builder(this).setTitle("通讯录多选需要权限")
                        .setMessage("请在应用权限中允许读取联系人，或返回名单手动添加。")
                        .setNegativeButton("返回",null)
                        .setPositiveButton("去设置",(d,i)->launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:"+getPackageName())))).show();
            }else dialog.warn("未获得通讯录权限，仍可手动添加");
        }
        if(code==38 && configureAfter && BluetoothPlan.granted(this))configure();
        if(code==19)status.postDelayed(()->prompt(),400);
    }
    protected void onPause(){status.removeCallbacks(refresh);super.onPause();}
}
