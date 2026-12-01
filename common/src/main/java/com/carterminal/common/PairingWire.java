package com.carterminal.common;
import java.io.*;
import java.math.BigInteger;
import org.bouncycastle.crypto.agreement.jpake.*;
public final class PairingWire {
    private static final int MAX_INTEGER = 512;
    private static void writeInt(DataOutputStream out, BigInteger value) throws IOException {
        byte[] data = value.toByteArray();
        if (data.length > MAX_INTEGER) throw new IOException("Invalid size");
        out.writeInt(data.length); out.write(data);
    }
    private static BigInteger readInt(DataInputStream in) throws IOException {
        int size = in.readInt();
        if (size < 1 || size > MAX_INTEGER) throw new IOException("Invalid size");
        byte[] data = new byte[size]; in.readFully(data); return new BigInteger(data);
    }
    private static void writeProof(DataOutputStream out, BigInteger[] proof) throws IOException {
        if (proof.length != 2) throw new IOException("Invalid proof");
        writeInt(out, proof[0]); writeInt(out, proof[1]);
    }
    private static BigInteger[] readProof(DataInputStream in) throws IOException {
        return new BigInteger[]{readInt(in),readInt(in)};
    }
    public static void writeRound1(DataOutputStream out,JPAKERound1Payload p) throws IOException {
        out.writeUTF(p.getParticipantId()); writeInt(out,p.getGx1()); writeInt(out,p.getGx2());
        writeProof(out,p.getKnowledgeProofForX1()); writeProof(out,p.getKnowledgeProofForX2()); out.flush();
    }
    public static JPAKERound1Payload readRound1(DataInputStream in) throws IOException {
        return new JPAKERound1Payload(in.readUTF(),readInt(in),readInt(in),readProof(in),readProof(in));
    }
    public static void writeRound2(DataOutputStream out,JPAKERound2Payload p) throws IOException {
        out.writeUTF(p.getParticipantId()); writeInt(out,p.getA()); writeProof(out,p.getKnowledgeProofForX2s()); out.flush();
    }
    public static JPAKERound2Payload readRound2(DataInputStream in) throws IOException {
        return new JPAKERound2Payload(in.readUTF(),readInt(in),readProof(in));
    }
    public static void writeRound3(DataOutputStream out,JPAKERound3Payload p) throws IOException {
        out.writeUTF(p.getParticipantId()); writeInt(out,p.getMacTag()); out.flush();
    }
    public static JPAKERound3Payload readRound3(DataInputStream in) throws IOException {
        return new JPAKERound3Payload(in.readUTF(),readInt(in));
    }
}
