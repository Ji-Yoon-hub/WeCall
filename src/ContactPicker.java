package local.wecall;

import android.app.Activity;
import android.database.Cursor;
import android.provider.ContactsContract.Contacts;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static local.wecall.HomeViews.*;

final class ContactPicker {
    static void open(Activity owner,Sheet parent,List<String> draft,Runnable refresh){
        Sheet d=new Sheet(owner,"通讯录多选","");
        LinearLayout header=d.group(true);
        TextView info=d.text("正在读取通讯录姓名…",13,GRAY,false);
        header.addView(info);
        EditText search=new EditText(owner);
        search.setSingleLine(true);
        search.setHint("搜索姓名");
        search.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        header.addView(search);
        ListView rows=new ListView(owner);
        d.useList(header,rows);
        Callers.Batch batch=new Callers.Batch();
        List<String> all=new ArrayList<>(),shown=new ArrayList<>();
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return shown.size();}
            public String getItem(int i){return shown.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View old,ViewGroup group){
                CheckBox box=old==null?new CheckBox(owner):(CheckBox)old;
                box.setFocusable(false);box.setClickable(false);
                box.setMinHeight(d.dp(48));box.setTextColor(INK);
                box.setText(getItem(i));box.setChecked(batch.names.contains(getItem(i)));
                return box;
            }
        };
        rows.setAdapter(adapter);
        d.action("取消",false,d::dismiss);
        TextView save=d.action("添加 (0/500)",true,()->{
            if(!parent.isShowing() || batch.names.isEmpty())return;
            draft.addAll(batch.names);refresh.run();d.dismiss();
        });
        save.setEnabled(false);save.setAlpha(.5f);
        rows.setOnItemClickListener((v,row,index,id)->{
            if(!batch.toggle(shown.get(index))){d.warn("每次最多选择 500 人");return;}
            int count=batch.names.size();
            save.setText("添加 ("+count+"/500)");
            save.setEnabled(count>0);save.setAlpha(count>0?1f:.5f);
            adapter.notifyDataSetChanged();
        });
        Runnable filter=()->{
            String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
            shown.clear();
            for(String name:all)if(name.toLowerCase(Locale.ROOT).contains(q))shown.add(name);
            info.setText(all.isEmpty()?"没有可添加的姓名":shown.isEmpty()?"未找到匹配姓名":"同名已合并，已在名单中的姓名已隐藏。请核对微信显示名。");
            adapter.notifyDataSetChanged();
            rows.setSelection(0);
        };
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){filter.run();}
        });
        d.show();
        Set<String> existing=new HashSet<>(draft);
        android.os.CancellationSignal signal=new android.os.CancellationSignal();
        d.setOnDismissListener(x->signal.cancel());
        new Thread(()->{
            Set<String> names=new LinkedHashSet<>();
            try(Cursor cursor=owner.getContentResolver().query(Contacts.CONTENT_URI,
                    new String[]{Contacts.DISPLAY_NAME},null,null,Contacts.SORT_KEY_PRIMARY,signal)){
                if(cursor==null)throw new IllegalStateException();
                while(cursor.moveToNext()){
                    if(signal.isCanceled())return;
                    if(cursor.isNull(0))continue;
                    String name=cursor.getString(0).replace('\r',' ').replace('\n',' ').trim();
                    if(!name.isEmpty() && !existing.contains(name))names.add(name);
                }
            }catch(RuntimeException e){
                owner.runOnUiThread(()->{if(d.isShowing())info.setText("无法读取姓名，请返回手动添加");});
                return;
            }
            owner.runOnUiThread(()->{
                if(!d.isShowing() || owner.isDestroyed())return;
                all.addAll(names);filter.run();
            });
        },"ContactNames").start();
    }
}
