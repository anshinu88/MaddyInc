package studio.maddy.player;
import android.app.*;
import android.os.*;
import android.graphics.*;
import android.net.Uri;
import android.widget.*;
import android.webkit.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.view.*;
import java.io.*;
import java.util.*;

public final class Main extends Activity {
    WebView web;
    ValueCallback<Uri[]> picker;
    PermissionRequest media;
    String[] requested;
    String start = "@START@";
    Uri home = Uri.parse(start);
    boolean trusted(Uri u) {
        return u!=null && "https".equals(u.getScheme()) && home.getHost().equals(u.getHost()) &&
            (u.getPort()==-1||u.getPort()==443);
    }
    boolean local = "@START@".startsWith("https://appassets.androidplatform.net/");
    void open(Uri uri) {
        if(uri==null||!"https".equals(uri.getScheme()))return;
        try { startActivity(new Intent(Intent.ACTION_VIEW,uri)); }
        catch(Exception e){Toast.makeText(this,"Open in Chrome to continue",Toast.LENGTH_LONG).show();}
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(13,14,16));
        getWindow().setNavigationBarColor(Color.BLACK);
        FrameLayout wrap=new FrameLayout(this);
        wrap.setBackgroundColor(Color.BLACK);
        web=new WebView(this);
        web.setBackgroundColor(Color.rgb(12,13,16));
        wrap.addView(web);
        wrap.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        setContentView(wrap);
        WebSettings s=web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setWebViewClient(new WebViewClient(){
            public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){
                Uri u=r.getUrl();
                if(trusted(u)&&!u.getPath().endsWith(".apk"))return false;
                if(r.isForMainFrame())open(u);
                return true;
            }
            public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r){
                Uri u=r.getUrl();
                if(!local||!trusted(u))return null;
                String f=u.getPath().substring(1);
                if(f.matches("[a-z]+[.](html|js|png|webp|jpg)")){
                    try{
                        String mime=f.endsWith(".html")?"text/html":f.endsWith(".js")?"application/javascript":f.endsWith(".png")?"image/png":f.endsWith(".webp")?"image/webp":"image/jpeg";
                        return new WebResourceResponse(mime,"UTF-8",getAssets().open(f));
                    } catch(Exception ignored){}
                }
                return new WebResourceResponse("text/plain","UTF-8",404,"Not found",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
            }
            public void onReceivedError(WebView w,WebResourceRequest r,WebResourceError err){
                if(r.isForMainFrame()&&!isFinishing())new AlertDialog.Builder(Main.this).setTitle("Cannot load this page").setMessage("Check your internet connection and try again.").setPositiveButton("Retry",(d,i)->web.loadUrl(start)).setNegativeButton("Close",(d,i)->finish()).show();
            }
        });
        web.setDownloadListener((url,ua,cd,mime,len)->open(Uri.parse(url)));
        web.setWebChromeClient(new WebChromeClient(){
            public void onPermissionRequest(PermissionRequest request){
                if(media!=null||!trusted(request.getOrigin())){request.deny();return;}
                List<String> permissions=new ArrayList<>();
                for(String res:request.getResources()){
                    if(res.equals(PermissionRequest.RESOURCE_AUDIO_CAPTURE)&&start.endsWith("/ludo.html"))permissions.add("android.permission.RECORD_AUDIO");
                    else if(res.equals(PermissionRequest.RESOURCE_VIDEO_CAPTURE)&&home.getHost().startsWith("poseaura."))permissions.add("android.permission.CAMERA");
                    else { request.deny();return; }
                }
                if(permissions.isEmpty()){request.deny();return;}
                media=request;requested=permissions.toArray(new String[0]);
                requestPermissions(requested,121);
            }
            public void onPermissionRequestCanceled(PermissionRequest r){if(media==r)media=null;}
            public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams params){
                if(picker!=null)picker.onReceiveValue(null);
                picker=cb;
                Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
                try{startActivityForResult(intent,122);}catch(Exception e){picker=null;return false;}
                return true;
            }
        });
        if(!local){
            Button browser=new Button(this);
            browser.setText("↗");
            browser.setContentDescription("Open current page in browser");
            browser.setOnClickListener(v->open(Uri.parse(web.getUrl()==null?start:web.getUrl())));
            int side=(int)(getResources().getDisplayMetrics().density*44);
            wrap.addView(browser,new FrameLayout.LayoutParams(side,side,Gravity.RIGHT|Gravity.CENTER_VERTICAL));
            browser.setAlpha(.72f);
        }
        if(state==null||web.restoreState(state)==null)web.loadUrl(start);
    }
    public void onRequestPermissionsResult(int request,String[] p,int[] results){
        super.onRequestPermissionsResult(request,p,results);
        if(request==121&&media!=null){
            boolean ok=results.length==requested.length;
            for(int r:results)ok&=r==PackageManager.PERMISSION_GRANTED;
            if(ok)media.grant(media.getResources());else media.deny();media=null;
        }
    }
    protected void onActivityResult(int req,int res,Intent data){
        super.onActivityResult(req,res,data);
        if(req==122&&picker!=null){
            ArrayList<Uri> uris=new ArrayList<>();
            if(res==RESULT_OK&&data!=null){
                if(data.getClipData()!=null){
                    ClipData c=data.getClipData();
                    for(int i=0;i<c.getItemCount();i++)uris.add(c.getItemAt(i).getUri());
                }else if(data.getData()!=null)uris.add(data.getData());
            }
            uris.removeIf(u->u==null||!"content".equals(u.getScheme()));
            picker.onReceiveValue(uris.isEmpty()?null:uris.toArray(new Uri[0]));picker=null;
        }
    }
    public void onBackPressed(){if(web.canGoBack())web.goBack();else super.onBackPressed();}
    protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);web.saveState(out);}
    protected void onPause(){web.onPause();super.onPause();}
    protected void onResume(){super.onResume();web.onResume();}
    protected void onDestroy(){web.destroy();super.onDestroy();}
}
