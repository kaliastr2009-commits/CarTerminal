package com.carterminal.common;
import java.io.*;
import java.net.Socket;
import java.security.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
public final class TcpAuth {
 private static byte[] proof(String secret,byte[] server,byte[] client,int role,int port)throws Exception{
  if(secret==null||!secret.matches("[0-9a-fA-F]{64}"))throw new SecurityException("Pair again");
  byte[] key=new byte[32];for(int i=0;i<32;i++)key[i]=(byte)Integer.parseInt(secret.substring(i*2,i*2+2),16);
  Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(key,"HmacSHA256"));java.util.Arrays.fill(key,(byte)0);
  mac.update((byte)role);mac.update((byte)(port>>8));mac.update((byte)port);mac.update(server);return mac.doFinal(client);
 }
 public static void authenticate(Socket socket,String secret,boolean server,int port)throws Exception{
  socket.setSoTimeout(7000);
  DataInputStream in=new DataInputStream(socket.getInputStream());DataOutputStream out=new DataOutputStream(socket.getOutputStream());
  byte[] a=new byte[32],b=new byte[32],received=new byte[32];
  if(server){new SecureRandom().nextBytes(a);out.write(a);out.flush();in.readFully(b);in.readFully(received);
   if(!MessageDigest.isEqual(received,proof(secret,a,b,1,port)))throw new SecurityException("Unpaired client");
   out.write(proof(secret,a,b,2,port));out.flush();
  }else{in.readFully(a);new SecureRandom().nextBytes(b);out.write(b);out.write(proof(secret,a,b,1,port));out.flush();in.readFully(received);
   if(!MessageDigest.isEqual(received,proof(secret,a,b,2,port)))throw new SecurityException("Unpaired server");
  }
 }
}
