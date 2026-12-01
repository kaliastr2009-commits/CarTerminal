package com.carterminal.common;
import android.content.Context;
import android.content.pm.*;
import android.os.Build;
import java.io.File;
import java.util.HashSet;
import java.util.Set;
public final class UpdateVerifier {
    private static int signatureFlags(){
        return Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
    }
    private static long version(PackageInfo info){
        return Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;
    }
    private static Set<Signature> signatures(PackageInfo info){
        Signature[] values;
        if(Build.VERSION.SDK_INT>=28){
            if(info.signingInfo==null)throw new SecurityException("No signing info");
            values=info.signingInfo.getApkContentsSigners();
        }else{values=info.signatures;}
        Set<Signature> result=new HashSet<>();
        if(values!=null)for(Signature signature:values)result.add(signature);
        if(result.isEmpty())throw new SecurityException("Unsigned APK");
        return result;
    }
    public static long installedVersion(Context context)throws Exception{
        return version(context.getPackageManager().getPackageInfo(context.getPackageName(),0));
    }
    public static long verify(Context context,File apk)throws Exception{
        PackageManager pm=context.getPackageManager();
        int flags=signatureFlags();
        PackageInfo installed=pm.getPackageInfo(context.getPackageName(),flags);
        PackageInfo update=pm.getPackageArchiveInfo(apk.getAbsolutePath(),flags);
        if(update==null)throw new SecurityException("Invalid APK");
        if(!installed.packageName.equals(update.packageName))throw new SecurityException("Wrong application");
        if(!signatures(installed).equals(signatures(update)))throw new SecurityException("Signature mismatch");
        if(version(update)<=version(installed))throw new SecurityException("Not a newer version");
        return version(update);
    }
}
