package com.ornek.ilachatirlatici;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class MainActivity extends Activity {
    private static final String PREF = "ilac_hatirlatici";
    private static final String KEY_MEDS = "medicines";
    private static final String KEY_HIST = "dose_history";
    private static final String CHANNEL = "ilac_hatirlatma";
    private static final int GREEN = Color.rgb(22,128,91);
    private static final int LGREEN = Color.rgb(226,244,232);
    private static final int RED = Color.rgb(190,55,55);
    private static final int LRED = Color.rgb(255,235,235);
    private static final int DARK = Color.rgb(35,40,38);
    private static final int GRAY = Color.rgb(110,115,112);
    private static final int LGRAY = Color.rgb(245,247,246);
    private static final int BLUE = Color.rgb(45,105,190);
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private SharedPreferences prefs;
    private LinearLayout root, bottomNav;
    private String tab = "today", filter = "week";
    private String expandedId = null;
    private final List<Medicine> meds = new ArrayList<>();

    private static class Medicine {
        String id, name, amount;
        boolean everyDay = true;
        List<Integer> days = new ArrayList<>();
        List<DoseTime> times = new ArrayList<>();
    }
    private static class DoseTime { String id; int hour, minute; }

    private int dp(float v){ return (int)(v*getResources().getDisplayMetrics().density+0.5f); }
    private DoseTime copyTime(DoseTime t){
        DoseTime c=new DoseTime(); c.id=t.id; c.hour=t.hour; c.minute=t.minute; return c;
    }

    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        prefs = getSharedPreferences(PREF, MODE_PRIVATE);
        createChannel(); loadMeds(); askNotifPermission(); scheduleAll();
        showToday();
    }
    @Override protected void onResume(){
        super.onResume();
        if(prefs!=null && root!=null && !"add".equals(tab)){ loadMeds(); render(); }
    }

    // ---------- VERİ ----------
    private void loadMeds(){
        meds.clear();
        try{
            JSONArray a = new JSONArray(prefs.getString(KEY_MEDS,"[]"));
            for(int i=0;i<a.length();i++){
                JSONObject o=a.getJSONObject(i); Medicine m=new Medicine();
                m.id=o.getString("id"); m.name=o.getString("name");
                m.amount=o.optString("amount","1 tablet");
                m.everyDay=o.optBoolean("everyDay",true);
                JSONArray d=o.optJSONArray("days");
                if(d!=null) for(int j=0;j<d.length();j++) m.days.add(d.getInt(j));
                JSONArray t=o.optJSONArray("times");
                if(t!=null) for(int j=0;j<t.length();j++){
                    JSONObject to=t.getJSONObject(j); DoseTime dt=new DoseTime();
                    dt.id=to.getString("id"); dt.hour=to.getInt("hour"); dt.minute=to.getInt("minute");
                    m.times.add(dt);
                }
                meds.add(m);
            }
        }catch(Exception e){ e.printStackTrace(); }
    }
    private void saveMeds(){
        try{
            JSONArray a=new JSONArray();
            for(Medicine m:meds){
                JSONObject o=new JSONObject();
                o.put("id",m.id); o.put("name",m.name); o.put("amount",m.amount);
                o.put("everyDay",m.everyDay);
                JSONArray d=new JSONArray(); for(int x:m.days) d.put(x); o.put("days",d);
                JSONArray t=new JSONArray();
                for(DoseTime dt:m.times){
                    JSONObject to=new JSONObject();
                    to.put("id",dt.id); to.put("hour",dt.hour); to.put("minute",dt.minute);
                    t.put(to);
                }
                o.put("times",t); a.put(o);
            }
            prefs.edit().putString(KEY_MEDS,a.toString()).apply();
        }catch(Exception e){ e.printStackTrace(); }
    }
    private JSONObject history(){
        try{ return new JSONObject(prefs.getString(KEY_HIST,"{}")); }
        catch(Exception e){ return new JSONObject(); }
    }
    private String dateKey(Calendar c){
        return new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(c.getTime());
    }
    private String todayKey(){ return dateKey(Calendar.getInstance()); }
    private String displayDate(String key){
        try{
            Date d=new SimpleDateFormat("yyyy-MM-dd",Locale.US).parse(key);
            return new SimpleDateFormat("dd.MM.yyyy EEEE",new Locale("tr","TR")).format(d);
        }catch(Exception e){ return key; }
    }
    private String status(String date,String mid,String tid){
        JSONObject day=history().optJSONObject(date);
        return day==null ? "pending" : day.optString(mid+"_"+tid,"pending");
    }
    private void setStatus(String date,String mid,String tid,String s){
        try{
            JSONObject h=history();
            JSONObject day=h.optJSONObject(date);
            if(day==null) day=new JSONObject();
            day.put(mid+"_"+tid,s); h.put(date,day);
            prefs.edit().putString(KEY_HIST,h.toString()).apply();
        }catch(Exception e){ e.printStackTrace(); }
        render();
    }

    // ---------- EKRAN ----------
    private void baseLayout(){
        LinearLayout outer=new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(Color.WHITE);
        ScrollView sv=new ScrollView(this);
        root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18),dp(18),dp(18),dp(8));
        sv.addView(root,new ScrollView.LayoutParams(MATCH,WRAP));
        outer.addView(sv,new LinearLayout.LayoutParams(MATCH,0,1));
        bottomNav=new LinearLayout(this);
        bottomNav.setOrientation(LinearLayout.HORIZONTAL);
        bottomNav.setPadding(dp(8),dp(6),dp(8),dp(6));
        outer.addView(bottomNav,new LinearLayout.LayoutParams(MATCH,dp(70)));
        setContentView(outer);
    }
    private void render(){ if("history".equals(tab)) showHistory(); else showToday(); }

    private void showToday(){
        tab="today"; baseLayout();
        root.addView(text("İlaç Hatırlatıcı",28,true,DARK),params(WRAP,WRAP,0,4,0,2));
        root.addView(text("İlacını unutma, sağlığını takip et.",15,false,GRAY),params(WRAP,WRAP,0,0,0,16));

        TextView streak=text("🔥  "+streak()+" gündür düzenli içiyorsun",19,true,GREEN);
        streak.setGravity(Gravity.CENTER);
        streak.setBackground(round(LGREEN,14));
        streak.setPadding(dp(10),dp(18),dp(10),dp(18));
        root.addView(streak,params(MATCH,WRAP,0,0,0,18));

        root.addView(text("İlaçlarım",22,true,DARK),params(WRAP,WRAP,0,0,0,12));

        if(meds.isEmpty()){
            TextView empty=text("Henüz ilaç eklenmedi.",18,false,GRAY);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(12),dp(30),dp(12),dp(30));
            root.addView(empty,params(MATCH,WRAP,0,0,0,10));
        }

        int weekday=Calendar.getInstance().get(Calendar.DAY_OF_WEEK);
        for(Medicine m:meds) medicineTab(m,weekday);

        TextView note=text("Doktorunuzun önerdiği ilaç kullanım programına uyunuz. Bu uygulama tıbbi tavsiye veya doz önerisi vermez.",11,false,GRAY);
        note.setGravity(Gravity.CENTER);
        note.setPadding(dp(4),dp(12),dp(4),dp(8));
        root.addView(note,params(MATCH,WRAP,0,10,0,4));

        Button add=button("+ İlaç Ekle",GREEN,Color.WHITE,24);
        root.addView(add,params(MATCH,66,0,12,0,12));
        add.setOnClickListener(v->showAddPage(null));
        bottomMenu();
    }

    private void medicineTab(Medicine m,int weekday){
        boolean open=m.id.equals(expandedId);
        StringBuilder times=new StringBuilder();
        for(DoseTime t:m.times){
            if(times.length()>0) times.append("  •  ");
            times.append(fmt(t.hour,t.minute));
        }
        Button head=button((open?"▼  ":"▶  ")+m.name+"\n"+times, open?GREEN:LGRAY,
                open?Color.WHITE:DARK, 22);
        head.setGravity(Gravity.CENTER);
        root.addView(head,params(MATCH,84,0,0,0,10));
        head.setOnClickListener(v->{
            expandedId = open ? null : m.id;
            showToday();
        });

        if(!open) return;

        if(!scheduled(m,weekday)){
            TextView none=text("Bu ilaç bugün planlı değil.",16,false,GRAY);
            none.setGravity(Gravity.CENTER);
            none.setPadding(dp(10),dp(14),dp(10),dp(14));
            root.addView(none,params(MATCH,WRAP,8,0,8,12));
        }else{
            for(DoseTime t:m.times) doseCard(m,t,todayKey());
        }

        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(row,params(MATCH,56,8,2,8,14));
        Button edit=button("✏️ Düzenle",BLUE,Color.WHITE,17);
        Button del=button("🗑 Sil",RED,Color.WHITE,17);
        LinearLayout.LayoutParams p1=new LinearLayout.LayoutParams(0,dp(56),1); p1.rightMargin=dp(5);
        LinearLayout.LayoutParams p2=new LinearLayout.LayoutParams(0,dp(56),1); p2.leftMargin=dp(5);
        row.addView(edit,p1); row.addView(del,p2);
        edit.setOnClickListener(v->showAddPage(m));
        del.setOnClickListener(v->new AlertDialog.Builder(this)
            .setTitle(m.name+" silinsin mi?")
            .setMessage("Bu ilaç ve hatırlatmaları silinecek. Geçmiş kayıtların kalacak.")
            .setNegativeButton("Vazgeç",null)
            .setPositiveButton("Sil",(d,w)->{
                for(DoseTime t:m.times) cancelAlarm(m,t);
                meds.remove(m); saveMeds();
                expandedId=null; showToday();
                toast(m.name+" silindi.");
            }).show());
    }

    private boolean scheduled(Medicine m,int weekday){
        return m.everyDay || m.days.contains(weekday);
    }

    private void doseCard(Medicine m,DoseTime t,String date){
        String s=status(date,m.id,t.id);
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14),dp(14),dp(14),dp(14));
        card.setBackground(round("taken".equals(s)?LGREEN:"forgotten".equals(s)?LRED:LGRAY,14));
        root.addView(card,params(MATCH,WRAP,8,0,8,12));

        card.addView(text(fmt(t.hour,t.minute)+"  •  "+m.amount,19,true,DARK),
                params(WRAP,WRAP,0,0,0,10));
        if("taken".equals(s)) card.addView(text("✓ İlaç alındı",16,true,GREEN),params(WRAP,WRAP,0,0,0,8));
        if("forgotten".equals(s)) card.addView(text("✕ Alınmadı olarak işaretlendi",16,true,RED),params(WRAP,WRAP,0,0,0,8));

        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        card.addView(row,new LinearLayout.LayoutParams(MATCH,dp(60)));
        Button ok=button("✓ İçtim",GREEN,Color.WHITE,18);
        Button no=button("✕ Unuttum",RED,Color.WHITE,18);
        LinearLayout.LayoutParams p1=new LinearLayout.LayoutParams(0,dp(60),1); p1.rightMargin=dp(5);
        LinearLayout.LayoutParams p2=new LinearLayout.LayoutParams(0,dp(60),1); p2.leftMargin=dp(5);
        row.addView(ok,p1); row.addView(no,p2);
        ok.setOnClickListener(v->setStatus(date,m.id,t.id,"taken"));
        no.setOnClickListener(v->setStatus(date,m.id,t.id,"forgotten"));
    }

    // ---------- İLAÇ EKLE / DÜZENLE ----------
    private void showAddPage(Medicine editing){
        tab="add";
        LinearLayout outer=new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(Color.WHITE);

        ScrollView sv=new ScrollView(this);
        LinearLayout form=new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20),dp(18),dp(20),dp(18));
        sv.addView(form,new ScrollView.LayoutParams(MATCH,WRAP));
        outer.addView(sv,new LinearLayout.LayoutParams(MATCH,0,1));

        form.addView(text(editing==null?"Yeni ilaç ekle":"İlacı düzenle",26,true,DARK),
                params(MATCH,WRAP,0,0,0,16));

        EditText name=new EditText(this);
        name.setHint("İlaç adı"); name.setTextSize(18); name.setSingleLine(true);
        if(editing!=null) name.setText(editing.name);
        form.addView(name,new LinearLayout.LayoutParams(MATCH,dp(60)));

        EditText amount=new EditText(this);
        amount.setHint("Miktar (Örn. 1 tablet)");
        amount.setText(editing!=null?editing.amount:"1 tablet");
        amount.setTextSize(18); amount.setSingleLine(true);
        form.addView(amount,new LinearLayout.LayoutParams(MATCH,dp(60)));

        form.addView(text("İlaç saatleri",19,true,DARK),params(MATCH,WRAP,0,12,0,8));
        List<DoseTime> selected=new ArrayList<>();
        LinearLayout timesBox=new LinearLayout(this);
        timesBox.setOrientation(LinearLayout.VERTICAL);
        form.addView(timesBox);

        String[] labels={"Sabah","Öğle","Akşam","Gece"};
        int[] presetHours={8,13,19,23};
        List<DoseTime> leftover=new ArrayList<>();
        if(editing!=null) for(DoseTime t:editing.times) leftover.add(copyTime(t));

        for(int i=0;i<4;i++){
            DoseTime found=null;
            for(DoseTime t:leftover){
                if(t.hour==presetHours[i] && t.minute==0){ found=t; break; }
            }
            if(found!=null) leftover.remove(found);
            preset(timesBox,selected,labels[i],presetHours[i],0,found);
        }
        for(DoseTime t:leftover){
            selected.add(t);
            customRow(timesBox,selected,t);
        }

        Button another=button("+ Başka saat ekle",BLUE,Color.WHITE,17);
        form.addView(another,params(MATCH,56,0,8,0,8));
        another.setOnClickListener(v->{
            Calendar now=Calendar.getInstance();
            new TimePickerDialog(this,(view,h,min)->{
                DoseTime dt=new DoseTime();
                dt.id=UUID.randomUUID().toString(); dt.hour=h; dt.minute=min;
                selected.add(dt); customRow(timesBox,selected,dt);
            },now.get(Calendar.HOUR_OF_DAY),now.get(Calendar.MINUTE),true).show();
        });

        form.addView(text("Tekrar günleri",19,true,DARK),params(MATCH,WRAP,0,12,0,8));
        CheckBox every=new CheckBox(this);
        every.setText("Her gün"); every.setTextSize(17);
        every.setChecked(editing==null || editing.everyDay);
        form.addView(every);

        String[] names={"Pazartesi","Salı","Çarşamba","Perşembe","Cuma","Cumartesi","Pazar"};
        int[] days={Calendar.MONDAY,Calendar.TUESDAY,Calendar.WEDNESDAY,Calendar.THURSDAY,
                    Calendar.FRIDAY,Calendar.SATURDAY,Calendar.SUNDAY};
        CheckBox[] checks=new CheckBox[7];
        for(int i=0;i<7;i++){
            checks[i]=new CheckBox(this);
            checks[i].setText(names[i]); checks[i].setTextSize(16);
            checks[i].setChecked(editing==null || editing.days.contains(days[i]));
            checks[i].setEnabled(!every.isChecked());
            form.addView(checks[i]);
        }
        every.setOnCheckedChangeListener((b,checked)->{
            for(CheckBox c:checks) c.setEnabled(!checked);
        });

        LinearLayout bar=new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(dp(12),dp(8),dp(12),dp(8));
        bar.setBackgroundColor(Color.WHITE);
        Button cancel=button("İptal",LGRAY,DARK,18);
        Button save=button(editing==null?"Kaydet":"Güncelle",GREEN,Color.WHITE,20);
        LinearLayout.LayoutParams pc=new LinearLayout.LayoutParams(0,dp(64),1); pc.rightMargin=dp(5);
        LinearLayout.LayoutParams ps=new LinearLayout.LayoutParams(0,dp(64),2); ps.leftMargin=dp(5);
        bar.addView(cancel,pc); bar.addView(save,ps);
        outer.addView(bar,new LinearLayout.LayoutParams(MATCH,dp(80)));
        setContentView(outer);

        cancel.setOnClickListener(v->showToday());
        save.setOnClickListener(v->{
            String n=name.getText().toString().trim();
            String a=amount.getText().toString().trim();
            if(n.isEmpty()){ toast("İlaç adını yazmalısın."); return; }
            if(a.isEmpty()){ toast("Miktar bilgisini yazmalısın."); return; }
            if(selected.isEmpty()){ toast("En az bir ilaç saati seçmelisin."); return; }

            List<Integer> chosenDays=new ArrayList<>();
            for(int i=0;i<7;i++) if(checks[i].isChecked()) chosenDays.add(days[i]);
            if(!every.isChecked() && chosenDays.isEmpty()){
                toast("En az bir gün seçmelisin."); return;
            }

            Medicine m = editing!=null ? editing : new Medicine();
            if(editing!=null){
                for(DoseTime t:m.times) cancelAlarm(m,t);
            }else{
                m.id=UUID.randomUUID().toString();
            }
            m.name=n; m.amount=a;
            m.everyDay=every.isChecked();
            m.days.clear(); m.days.addAll(chosenDays);
            m.times.clear(); m.times.addAll(selected);
            if(editing==null) meds.add(m);
            saveMeds();
            for(DoseTime t:m.times) schedule(m,t);
            expandedId=m.id;
            showToday();
            toast(editing==null?"İlaç kaydedildi.":"İlaç güncellendi.");
        });
    }

    private void preset(LinearLayout box,List<DoseTime> selected,String label,
                        int hour,int minute,DoseTime existing){
        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(row,params(MATCH,58,0,0,0,4));
        CheckBox cb=new CheckBox(this);
        cb.setText(label); cb.setTextSize(17);
        row.addView(cb,new LinearLayout.LayoutParams(0,MATCH,1));

        final int[] curHour={existing!=null?existing.hour:hour};
        final int[] curMin={existing!=null?existing.minute:minute};
        final DoseTime[] current={existing};
        if(existing!=null) selected.add(existing);

        Button tb=button(fmt(curHour[0],curMin[0]),BLUE,Color.WHITE,16);
        row.addView(tb,new LinearLayout.LayoutParams(dp(115),dp(52)));

        cb.setChecked(existing!=null);
        cb.setOnCheckedChangeListener((b,checked)->{
            if(checked){
                if(current[0]==null){
                    DoseTime dt=new DoseTime();
                    dt.id=UUID.randomUUID().toString();
                    dt.hour=curHour[0]; dt.minute=curMin[0];
                    current[0]=dt; selected.add(dt);
                }
            }else if(current[0]!=null){
                selected.remove(current[0]); current[0]=null;
            }
        });
        tb.setOnClickListener(v->new TimePickerDialog(this,(view,h,min)->{
            curHour[0]=h; curMin[0]=min;
            tb.setText(fmt(h,min));
            if(current[0]!=null){ current[0].hour=h; current[0].minute=min; }
        },curHour[0],curMin[0],true).show());
    }

    private void customRow(LinearLayout box,List<DoseTime> selected,DoseTime dt){
        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(row,params(MATCH,58,0,0,0,4));
        row.addView(text("Ek saat",17,true,DARK),new LinearLayout.LayoutParams(0,MATCH,1));
        Button tb=button(fmt(dt.hour,dt.minute),BLUE,Color.WHITE,16);
        row.addView(tb,new LinearLayout.LayoutParams(dp(115),dp(52)));
        Button del=button("Sil",RED,Color.WHITE,14);
        LinearLayout.LayoutParams dp2=new LinearLayout.LayoutParams(dp(65),dp(52));
        dp2.leftMargin=dp(6);
        row.addView(del,dp2);
        tb.setOnClickListener(v->new TimePickerDialog(this,(view,h,min)->{
            dt.hour=h; dt.minute=min; tb.setText(fmt(h,min));
        },dt.hour,dt.minute,true).show());
        del.setOnClickListener(v->{ selected.remove(dt); box.removeView(row); });
    }

    // ---------- GEÇMİŞ ----------
    private int filterDays(){
        if("yesterday".equals(filter)) return 1;
        if("month".equals(filter)) return 30;
        return 7;
    }
    private Calendar filterStart(){
        Calendar c=Calendar.getInstance();
        if("yesterday".equals(filter)) c.add(Calendar.DAY_OF_YEAR,-1);
        return c;
    }

    private void showHistory(){
        tab="history"; baseLayout();
        root.addView(text("İlaç Geçmişim",27,true,DARK),params(MATCH,WRAP,0,0,0,16));
        LinearLayout filters=new LinearLayout(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(filters,params(MATCH,58,0,0,0,16));
        Button y=button("Dün","yesterday".equals(filter)?GREEN:LGRAY,
                "yesterday".equals(filter)?Color.WHITE:DARK,14);
        Button wk=button("Bu Hafta","week".equals(filter)?GREEN:LGRAY,
                "week".equals(filter)?Color.WHITE:DARK,14);
        Button mo=button("Bu Ay","month".equals(filter)?GREEN:LGRAY,
                "month".equals(filter)?Color.WHITE:DARK,14);
        equal(filters,y); equal(filters,wk); equal(filters,mo);
        y.setOnClickListener(v->{ filter="yesterday"; showHistory(); });
        wk.setOnClickListener(v->{ filter="week"; showHistory(); });
        mo.setOnClickListener(v->{ filter="month"; showHistory(); });

        int taken=0,forgotten=0,pending=0;
        JSONObject h=history();
        Calendar c=filterStart();
        for(int i=0;i<filterDays();i++){
            JSONObject day=h.optJSONObject(dateKey(c));
            if(day!=null && day.names()!=null){
                for(int j=0;j<day.length();j++){
                    String s=day.optString(day.names().optString(j),"pending");
                    if("taken".equals(s)) taken++;
                    else if("forgotten".equals(s)) forgotten++;
                    else pending++;
                }
            }
            c.add(Calendar.DAY_OF_YEAR,-1);
        }
        int total=taken+forgotten+pending;
        int pct=total==0?0:Math.round(taken*100f/total);

        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16),dp(16),dp(16),dp(16));
        card.setBackground(round(LGREEN,14));
        root.addView(card,params(MATCH,WRAP,0,0,0,16));
        TextView p=text("%"+pct,30,true,GREEN); p.setGravity(Gravity.CENTER);
        card.addView(p);
        TextView sum=text(taken+" içildi  •  "+forgotten+" unutuldu  •  "+pending+" işaretlenmedi",15,false,DARK);
        sum.setGravity(Gravity.CENTER);
        card.addView(sum,params(MATCH,WRAP,0,6,0,0));

        Calendar cal=filterStart();
        boolean any=false;
        for(int i=0;i<filterDays();i++){
            String date=dateKey(cal);
            JSONObject day=h.optJSONObject(date);
            if(day!=null && day.length()>0 && day.names()!=null){
                any=true;
                root.addView(text(displayDate(date),19,true,DARK),params(MATCH,WRAP,0,10,0,6));
                for(int j=0;j<day.length();j++){
                    String key=day.names().optString(j);
                    String[] parts=key.split("_",2);
                    if(parts.length!=2) continue;
                    Medicine m=findMed(parts[0]); if(m==null) continue;
                    DoseTime t=findTime(m,parts[1]); if(t==null) continue;
                    String s=day.optString(key,"pending");
                    String label="taken".equals(s)?"✓ İçildi":"forgotten".equals(s)?"✕ Unutuldu":"Bekliyor";
                    int col="taken".equals(s)?GREEN:"forgotten".equals(s)?RED:GRAY;
                    TextView item=text(m.name+"  •  "+fmt(t.hour,t.minute)+"  •  "+label,16,true,col);
                    item.setPadding(dp(12),dp(12),dp(12),dp(12));
                    item.setBackground(round(LGRAY,10));
                    root.addView(item,params(MATCH,WRAP,0,0,0,6));
                }
            }
            cal.add(Calendar.DAY_OF_YEAR,-1);
        }
        if(!any){
            TextView empty=text("Bu dönemde kayıt yok.",17,false,GRAY);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(12),dp(24),dp(12),dp(24));
            root.addView(empty,params(MATCH,WRAP,0,0,0,10));
        }
        bottomMenu();
    }

    private Medicine findMed(String id){
        for(Medicine m:meds) if(m.id.equals(id)) return m;
        return null;
    }
    private DoseTime findTime(Medicine m,String id){
        for(DoseTime t:m.times) if(t.id.equals(id)) return t;
        return null;
    }
    private int streak(){
        if(meds.isEmpty()) return 0;
        Calendar c=Calendar.getInstance(); int count=0;
        for(int i=0;i<365;i++){
            String date=dateKey(c);
            int weekday=c.get(Calendar.DAY_OF_WEEK);
            int planned=0,done=0;
            for(Medicine m:meds){
                if(!scheduled(m,weekday)) continue;
                for(DoseTime t:m.times){
                    planned++;
                    if("taken".equals(status(date,m.id,t.id))) done++;
                }
            }
            if(planned==0 || done!=planned) break;
            count++; c.add(Calendar.DAY_OF_YEAR,-1);
        }
        return count;
    }

    // ---------- ALARM ----------
    private void createChannel(){
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O){
            NotificationChannel ch=new NotificationChannel(CHANNEL,"İlaç hatırlatmaları",
                    NotificationManager.IMPORTANCE_HIGH);
            NotificationManager nm=getSystemService(NotificationManager.class);
            if(nm!=null) nm.createNotificationChannel(ch);
        }
    }
    private void askNotifPermission(){
        if(Build.VERSION.SDK_INT>=33 &&
           checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},101);
        }
    }
    private void scheduleAll(){
        for(Medicine m:meds) for(DoseTime t:m.times) schedule(m,t);
    }
    private PendingIntent alarmIntent(Medicine m,DoseTime t,String date){
        Intent intent=new Intent(this,AlarmReceiver.class);
        intent.putExtra("medicineId",m.id);
        intent.putExtra("timeId",t.id);
        intent.putExtra("medicineName",m.name);
        intent.putExtra("amount",m.amount);
        if(date!=null) intent.putExtra("date",date);
        int code=(m.id+"_"+t.id).hashCode()&0x7fffffff;
        return PendingIntent.getBroadcast(this,code,intent,
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    private void cancelAlarm(Medicine m,DoseTime t){
        AlarmManager am=(AlarmManager)getSystemService(ALARM_SERVICE);
        if(am!=null) am.cancel(alarmIntent(m,t,null));
    }
    private void schedule(Medicine m,DoseTime t){
        Calendar now=Calendar.getInstance();
        Calendar next=Calendar.getInstance();
        next.set(Calendar.SECOND,0); next.set(Calendar.MILLISECOND,0);
        next.set(Calendar.HOUR_OF_DAY,t.hour); next.set(Calendar.MINUTE,t.minute);
        boolean found=false;
        for(int i=0;i<8;i++){
            if(scheduled(m,next.get(Calendar.DAY_OF_WEEK)) && next.after(now)){ found=true; break; }
            next.add(Calendar.DAY_OF_YEAR,1);
        }
        if(!found) return;
        PendingIntent pi=alarmIntent(m,t,dateKey(next));
        AlarmManager am=(AlarmManager)getSystemService(ALARM_SERVICE);
        if(am==null) return;
        try{
            if(Build.VERSION.SDK_INT>=31 && am.canScheduleExactAlarms())
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next.getTimeInMillis(),pi);
            else
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next.getTimeInMillis(),pi);
        }catch(SecurityException e){
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next.getTimeInMillis(),pi);
        }
    }

    // ---------- ALT MENÜ / GÖRSEL ----------
    private void bottomMenu(){
        bottomNav.removeAllViews();
        Button today=button("Bugün","today".equals(tab)?GREEN:LGRAY,
                "today".equals(tab)?Color.WHITE:DARK,17);
        Button hist=button("Geçmiş","history".equals(tab)?GREEN:LGRAY,
                "history".equals(tab)?Color.WHITE:DARK,17);
        equal(bottomNav,today); equal(bottomNav,hist);
        today.setOnClickListener(v->showToday());
        hist.setOnClickListener(v->showHistory());
    }
    private void equal(LinearLayout parent,Button b){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(56),1);
        p.setMargins(dp(4),dp(2),dp(4),dp(2));
        parent.addView(b,p);
    }
    private TextView text(String v,int size,boolean bold,int color){
        TextView t=new TextView(this);
        t.setText(v); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        if(bold) t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return t;
    }
    private Button button(String v,int bg,int fg,int size){
        Button b=new Button(this);
        b.setText(v); b.setTextSize(size); b.setTextColor(fg);
        b.setAllCaps(false); b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(56)); b.setMinimumHeight(dp(56));
        b.setPadding(dp(8),dp(6),dp(8),dp(6));
        b.setBackground(round(bg,12));
        return b;
    }
    private GradientDrawable round(int color,int radius){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius));
        return d;
    }
    private LinearLayout.LayoutParams params(int w,int h,int l,int t,int r,int b){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w,h>0?dp(h):h);
        p.setMargins(dp(l),dp(t),dp(r),dp(b));
        return p;
    }
    private String fmt(int h,int m){
        return String.format(Locale.getDefault(),"%02d:%02d",h,m);
    }
    private void toast(String s){ Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }
}
