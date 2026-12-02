import com.carterminal.common.ScrcpyVideoProtocol;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

class ScrcpyVideoProtocolTest {
    public static void main(String[] args) throws Exception {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);
        out.writeInt(ScrcpyVideoProtocol.H264);
        out.writeInt(0x80000000);out.writeInt(1024);out.writeInt(600);
        byte[] csd={0,0,0,1,0x67,0x42,0,0x1f};
        out.writeLong(1L<<62);out.writeInt(csd.length);out.write(csd);
        byte[] frame={0,0,0,1,0x65,1,2};
        out.writeLong((1L<<61)|123456L);out.writeInt(frame.length);out.write(frame);
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        ScrcpyVideoProtocol.verifyCodec(in);
        ScrcpyVideoProtocol.Item session=ScrcpyVideoProtocol.readItem(in);
        if(!session.session||session.width!=1024||session.height!=600)throw new AssertionError("session metadata parse failed");
        ScrcpyVideoProtocol.Item config=ScrcpyVideoProtocol.readItem(in);
        if(config.session||!config.config||!Arrays.equals(config.data,csd))throw new AssertionError("codec config parse failed");
        ScrcpyVideoProtocol.Item key=ScrcpyVideoProtocol.readItem(in);
        if(key.session||key.config||!key.keyFrame||key.ptsUs!=123456L||!Arrays.equals(key.data,frame))throw new AssertionError("key frame parse failed");
        try { ScrcpyVideoProtocol.verifyCodec(new DataInputStream(new ByteArrayInputStream(new byte[]{1,2,3,4}))); throw new AssertionError("non-H264 accepted"); }
        catch(IOException expected) { }
        System.out.println("Scrcpy H.264 stream metadata and packet framing: PASS");
    }
}
