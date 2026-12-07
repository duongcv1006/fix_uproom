package com.bhlnk.ocb;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.*;
import java.io.*;
import java.util.zip.*;

public class MainActivity extends Activity {
    private static final int PICK = 101;
    private Uri selected;
    private TextView details, log, install;
    private boolean ready;
    private int generation;
    private final int bg = 0xff17191d, panel = 0xff24272d, fg = 0xffeeeeee, accent = 0xffa8c7fa;
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView text(String value, int size) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(fg); return t;
    }
    private GradientDrawable shape(int color) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(14)); return d;
    }
    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(dp(14),dp(14),dp(14),dp(14)); return l;
    }
    private TextView button(String label, Runnable action) {
        TextView t = text(label,15); t.setGravity(Gravity.CENTER); t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(14),dp(12),dp(14),dp(12)); t.setBackground(shape(accent)); t.setTextColor(bg);
        t.setOnClickListener(v -> action.run()); return t;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = column(); root.setBackgroundColor(bg);
        TextView title = text("OCB  •  Local Update",22); title.setTypeface(Typeface.DEFAULT_BOLD); root.addView(title);
        LinearLayout card = column(); card.setBackground(shape(panel));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1,0,1); cp.topMargin=dp(12); cp.bottomMargin=dp(12); root.addView(card,cp);
        LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.END);
        row.addView(button("Info", () -> new AlertDialog.Builder(this).setTitle("Device information")
            .setMessage(android.os.Build.MANUFACTURER+" "+android.os.Build.MODEL+"\nAndroid "+android.os.Build.VERSION.RELEASE+"\n"+android.os.Build.DISPLAY)
            .setPositiveButton("OK",null).show()));
        row.addView(button("ROM",this::pick)); card.addView(row);
        ScrollView scroll = new ScrollView(this); details=text("Select an OTA file to view details",14);
        details.setPadding(0,dp(12),0,dp(12)); scroll.addView(details); card.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        install=button("Install",this::install); card.addView(install);
        log=text("Log\nReady — official updater only",13); root.addView(log); setContentView(root);
        String saved=getPreferences(MODE_PRIVATE).getString("rom_uri",null);
        if(saved!=null) inspect(Uri.parse(saved));
    }
    private void pick() {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i,PICK);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request!=PICK||result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        try { getContentResolver().takePersistableUriPermission(uri,data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getPreferences(MODE_PRIVATE).edit().putString("rom_uri",uri.toString()).apply();
        } catch(SecurityException ignored) { getPreferences(MODE_PRIVATE).edit().remove("rom_uri").apply(); }
        inspect(uri);
    }
    private void inspect(Uri uri) {
        selected=uri; ready=false; int ticket=++generation; details.setText("Reading ROM…");
        new Thread(() -> {
            StringBuilder out=new StringBuilder(); boolean valid=false; File tmp=null;
            try {
                try(Cursor c=getContentResolver().query(uri,null,null,null,null)) {
                    if(c!=null&&c.moveToFirst()) {
                        int n=c.getColumnIndex(OpenableColumns.DISPLAY_NAME), s=c.getColumnIndex(OpenableColumns.SIZE);
                        if(n>=0)out.append("File: ").append(c.getString(n)).append('\n');
                        if(s>=0&&!c.isNull(s))out.append("Size: ").append(c.getLong(s)/1048576L).append(" MB\n");
                    }
                }
                tmp=File.createTempFile("rom-", ".zip",getCacheDir());
                try(InputStream in=getContentResolver().openInputStream(uri); OutputStream os=new FileOutputStream(tmp)) {
                    if(in==null)throw new IOException("Cannot open ROM");
                    byte[] b=new byte[65536]; int n; while((n=in.read(b))!=-1)os.write(b,0,n);
                }
                try(ZipFile zip=new ZipFile(tmp)) {
                    ZipEntry payload=zip.getEntry("payload.bin");
                    valid=payload!=null&&zip.getEntry("payload_properties.txt")!=null;
                    if(payload!=null)out.append("Payload: ").append(payload.getSize()/1048576L).append(" MB\n");
                    for(String name:new String[]{"payload_properties.txt","META-INF/com/android/metadata"}) {
                        ZipEntry e=zip.getEntry(name); if(e==null)continue;
                        try(InputStream in=zip.getInputStream(e)) {
                            byte[] b=new byte[16384]; int n=0,k; while(n<b.length&&(k=in.read(b,n,b.length-n))>0)n+=k;
                            out.append('\n').append(name).append('\n').append(new String(b,0,n,java.nio.charset.StandardCharsets.UTF_8)).append('\n');
                        }
                    }
                    if(zip.getEntry("META-INF/com/oplus/wipe_data")!=null)out.append("\nWarning: package declares data wipe.\n");
                }
                out.append("\nSignature and compatibility not verified by OCB.");
            } catch(Exception e) { valid=false; out.append("\nCannot read ROM: ").append(e.getMessage()); }
            finally { if(tmp!=null)tmp.delete(); }
            final boolean ok=valid; final String report=out.toString();
            runOnUiThread(() -> { if(ticket!=generation||isFinishing()||isDestroyed())return; ready=ok; details.setText(report); log.setText(ok?"Log\nA/B OTA structure detected":"Log\nROM unavailable or unsupported"); });
        }).start();
    }
    private void install() {
        if(!ready||selected==null) { Toast.makeText(this,"Select a readable A/B OTA ZIP first",Toast.LENGTH_SHORT).show(); return; }
        new AlertDialog.Builder(this).setTitle("Official system update")
            .setMessage("Select the original ZIP again in the device updater if Local Update is available. The system checks signatures and compatibility. OCB cannot track installation progress.")
            .setPositiveButton("Open updater",(d,w)-> { if(OfficialUpdateLauncher.open(this))log.setText("Log\nOpened system update settings"); })
            .setNegativeButton("Cancel",null).show();
    }
}
