package bench.restrike;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class BenchClient {
    private static final String SOCK = "/data/local/tmp/restrike.sock";
    private static BenchClient inst;

    private LocalSocket sock;
    private DataInputStream in;
    private DataOutputStream out;

    public static synchronized BenchClient get() throws IOException {
        if (inst == null) {
            inst = new BenchClient();
            inst.open();
        }
        return inst;
    }

    private void open() throws IOException {
        sock = new LocalSocket();
        sock.connect(new LocalSocketAddress(SOCK));
        in = new DataInputStream(sock.getInputStream());
        out = new DataOutputStream(sock.getOutputStream());
    }

    public int pid() throws IOException {
        out.writeInt(1);
        out.flush();
        return in.readInt();
    }

    public byte[] read(long addr, int size) throws IOException {
        out.writeInt(2);
        out.writeLong(addr);
        out.writeInt(size);
        out.flush();
        if (in.readInt() != 0) return null;
        byte[] b = new byte[size];
        in.readFully(b);
        return b;
    }

    public boolean write(long addr, byte[] data) throws IOException {
        out.writeInt(3);
        out.writeLong(addr);
        out.writeInt(data.length);
        out.write(data);
        out.flush();
        return in.readInt() == 0;
    }

    public int readInt(long addr) throws IOException {
        byte[] b = read(addr, 4);
        if (b == null) return 0;
        return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).getInt();
    }

    public float readFloat(long addr) throws IOException {
        byte[] b = read(addr, 4);
        if (b == null) return 0f;
        return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).getFloat();
    }

    public float[] readFloats(long addr, int count) throws IOException {
        byte[] b = read(addr, count * 4);
        float[] f = new float[count];
        if (b == null) return f;
        ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < count; i++) f[i] = bb.getFloat();
        return f;
    }
}
