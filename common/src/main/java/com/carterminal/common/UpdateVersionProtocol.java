package com.carterminal.common;
import android.content.Context;
import java.io.*;
import javax.net.ssl.SSLSocket;
public final class UpdateVersionProtocol {
    public static final int PORT=8768;
    private static final int MAGIC=0x43545632;
    public static long query(SSLSocket socket)throws Exception{
        socket.setSoTimeout(10000);socket.startHandshake();
        DataOutputStream out=new DataOutputStream(socket.getOutputStream());
        DataInputStream in=new DataInputStream(socket.getInputStream());
        out.writeInt(MAGIC);out.flush();
        if(in.readInt()!=MAGIC)throw new IOException("Protocol mismatch");
        long version=in.readLong();
        if(version<=0)throw new IOException("Invalid version");
        return version;
    }
    public static void respond(Context context,SSLSocket socket)throws Exception{
        socket.setSoTimeout(10000);socket.startHandshake();
        DataInputStream in=new DataInputStream(socket.getInputStream());
        if(in.readInt()!=MAGIC)throw new IOException("Protocol mismatch");
        long version=UpdateVerifier.installedVersion(context);
        DataOutputStream out=new DataOutputStream(socket.getOutputStream());
        out.writeInt(MAGIC);out.writeLong(version);out.flush();
    }
}
