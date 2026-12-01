package com.carterminal.common;
import android.content.Context;
import java.io.IOException;
import java.net.Socket;
import java.net.InetSocketAddress;
public final class PairingClient {
    private final Context context;
    private final PairingStore store;
    public PairingClient(Context context) {
        this.context = context.getApplicationContext();
        this.store = new PairingStore(this.context);
    }
    public String pair(String pin) throws Exception {
        if (pin == null || !pin.matches("[0-9]{4}")) throw new IllegalArgumentException("Введите четыре цифры");
        String host = Discovery.findPhone(context);
        if (host == null) throw new IOException("Подключитесь к точке доступа телефона");
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, PairingConnection.PORT),5000);
            String fingerprint = PairingConnection.exchange(socket,pin,false);
            store.save(fingerprint);
            return host;
        }
    }
    public boolean isPaired() { return store.isPaired(); }
    public String getFingerprint() { return store.getFingerprint(); }
    public String getPhoneAddress() { return Discovery.findPhone(context); }
    public void reset() { store.reset(); }
}
