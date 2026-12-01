package com.carterminal.common;
import java.io.*;
import java.net.Socket;
import java.util.Arrays;
public final class PairingConnection {
    public static final int PORT = 8766;
    private static final int MAGIC = 0x43545032;
    public static String exchange(Socket socket, String pin, boolean phone) throws Exception {
        socket.setSoTimeout(10000);
        String role = phone ? "phone" : "terminal";
        String peer = phone ? "terminal" : "phone";
        DataInputStream in = new DataInputStream(socket.getInputStream());
        DataOutputStream out = new DataOutputStream(socket.getOutputStream());
        out.writeInt(MAGIC); out.flush();
        if (in.readInt() != MAGIC) throw new IOException("Protocol mismatch");
        PairingSession session = new PairingSession(role,pin);
        PairingWire.writeRound1(out,session.start());
        PairingWire.writeRound2(out,session.exchange(PairingWire.readRound1(in)));
        PairingWire.writeRound3(out,session.confirm(PairingWire.readRound2(in)));
        byte[] key = session.finish(PairingWire.readRound3(in));
        try {
            byte[] secret = PairingCrypto.authenticate(key,"carterminal","tcp-v1");
            StringBuilder hex = new StringBuilder();
            for(byte b:secret)hex.append(String.format(java.util.Locale.US,"%02x",b&255));
            Arrays.fill(secret,(byte)0);
            return hex.toString();
        } finally { Arrays.fill(key,(byte)0); }
    }
}
