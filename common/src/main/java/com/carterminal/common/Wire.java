package com.carterminal.common;
import java.io.*;
public final class Wire {
 public static final int CONFIG=1, FRAME=2, GESTURE=3, PING=4, PONG=5, MAX=4194304;
 public static void send(DataOutputStream o,int type,byte[] b)throws IOException { if(type<1||type>5||b.length>MAX)throw new IOException("packet"); synchronized(o){o.writeInt(0x4354524d);o.writeByte(type);o.writeInt(b.length);o.write(b);o.flush();} }
 public static Packet read(DataInputStream i)throws IOException {if(i.readInt()!=0x4354524d)throw new IOException("magic");int t=i.readUnsignedByte(),n=i.readInt();if(t<1||t>5||n<0||n>MAX)throw new IOException("packet");byte[] b=new byte[n];i.readFully(b);return new Packet(t,b);}
 public static final class Packet { public final int type; public final byte[] data; Packet(int t,byte[] b){type=t;data=b;} }
}
