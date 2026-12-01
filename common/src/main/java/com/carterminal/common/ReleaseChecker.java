package com.carterminal.common;
import org.json.JSONObject;
import org.json.JSONArray;
import java.net.URL;
import java.io.*;
import javax.net.ssl.HttpsURLConnection;
public final class ReleaseChecker {
    private static final String API="https://api.github.com/repos/kaliastr2009-commits/CarTerminal/releases/latest";
    public static JSONObject check() throws Exception {
        HttpsURLConnection connection=(HttpsURLConnection)new URL(API).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        connection.setRequestProperty("Accept","application/vnd.github+json");
        try {
            if(connection.getResponseCode()!=200)throw new IOException("GitHub unavailable");
            try(InputStream in=connection.getInputStream();ByteArrayOutputStream data=new ByteArrayOutputStream()){
                byte[] buffer=new byte[4096];int count;
                while((count=in.read(buffer))!=-1){
                    if(data.size()+count>1048576)throw new IOException("Response too large");
                    data.write(buffer,0,count);
                }
                JSONObject release=new JSONObject(data.toString("UTF-8"));
                if(release.optBoolean("draft")||release.optBoolean("prerelease"))throw new IOException("Unstable release");
                return release;
            }
        }finally{connection.disconnect();}
    }
    public static String findAsset(JSONObject release,String filename)throws Exception{
        JSONArray assets=release.getJSONArray("assets");
        for(int i=0;i<assets.length();i++){
            JSONObject asset=assets.getJSONObject(i);
            if(filename.equals(asset.getString("name"))&&"uploaded".equals(asset.optString("state"))){
                String url=asset.getString("browser_download_url");
                if(!url.startsWith("https://github.com/kaliastr2009-commits/CarTerminal/releases/download/"))throw new IOException("Invalid download URL");
                return url;
            }
        }
        throw new IOException("File not found: "+filename);
    }
}
