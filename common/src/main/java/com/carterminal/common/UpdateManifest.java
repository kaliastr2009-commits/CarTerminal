package com.carterminal.common;
import org.json.JSONObject;
import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
public final class UpdateManifest {
    private static final int MAX_JSON=65536;
    private static final long MAX_APK=128L*1024*1024;
    public static JSONObject load(JSONObject release)throws Exception{
        String url=ReleaseChecker.findAsset(release,"update.json");
        HttpsURLConnection connection=(HttpsURLConnection)new URL(url).openConnection();
        connection.setConnectTimeout(10000);connection.setReadTimeout(15000);
        try{
            if(connection.getResponseCode()!=200)throw new IOException("Manifest unavailable");
            try(InputStream in=connection.getInputStream();ByteArrayOutputStream data=new ByteArrayOutputStream()){
                byte[] buffer=new byte[4096];int count;
                while((count=in.read(buffer))!=-1){
                    if(data.size()+count>MAX_JSON)throw new IOException("Manifest too large");
                    data.write(buffer,0,count);
                }
                JSONObject manifest=new JSONObject(data.toString("UTF-8"));
                validate(release,manifest);return manifest;
            }
        }finally{connection.disconnect();}
    }
    private static void validate(JSONObject release,JSONObject manifest)throws Exception{
        if(manifest.getInt("schemaVersion")!=1)throw new IOException("Unsupported manifest");
        if(manifest.getLong("versionCode")<=0)throw new IOException("Invalid version");
        if(!release.getString("tag_name").equals(manifest.getString("releaseTag")))throw new IOException("Release mismatch");
        JSONObject files=manifest.getJSONObject("files");
        String[] names={"CarTerminal-Server.apk","CarTerminal-Client.apk"};
        for(String name:names){
            ReleaseChecker.findAsset(release,name);
            JSONObject file=files.getJSONObject(name);
            long size=file.getLong("size");String hash=file.getString("sha256");
            if(size<=0||size>MAX_APK)throw new IOException("Invalid APK size");
            if(!hash.matches("[a-fA-F0-9]{64}"))throw new IOException("Invalid SHA-256");
        }
    }
}
