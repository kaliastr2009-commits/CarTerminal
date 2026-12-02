package com.carterminal.client;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.carterminal.common.AdbAuthKey;
import com.carterminal.common.AdbPairClient;
import com.carterminal.common.AdbTlsIdentity;
import java.nio.file.Path;

/** Manual, local-network Android 11 wireless-debugging pairing flow. */
final class AdbWifiPairingDialog {
    interface Listener { void onPaired(String host, int connectPort, String deviceGuid); }

    static void show(Activity activity, String knownHost, Listener listener) {
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * activity.getResources().getDisplayMetrics().density);
        form.setPadding(pad, pad / 2, pad, pad);
        TextView instructions = new TextView(activity);
        instructions.setText("ADB работает в двух схемах: Redmi подключён к точке доступа TEYES как клиент, либо оба устройства подключены к одному роутеру. Интернет не нужен. Точка доступа самого Redmi подойдёт, только если MIUI оставляет «Беспроводную отладку» включённой и разрешает связь с подключёнными устройствами.\n\n"
                + "На Redmi откройте Настройки → Расширенные настройки → Для разработчиков → Беспроводная отладка → «Сопряжение с помощью кода». Введите IP телефона, порт сопряжения и 6‑значный код. Порт ADB случайный: CarTerminal сохранит его и будет обновлять IP/порт автоматически через mDNS. Если MIUI выключает ADB при включении точки доступа Redmi, используйте точку доступа TEYES или роутер.");
        form.addView(instructions);
        EditText host = field(activity, "IP телефона (например, 192.168.1.25)", InputType.TYPE_CLASS_TEXT);
        if (knownHost != null) host.setText(knownHost);
        EditText pairPort = field(activity, "Порт сопряжения", InputType.TYPE_CLASS_NUMBER);
        EditText connectPort = field(activity, "Основной порт ADB подключения", InputType.TYPE_CLASS_NUMBER);
        EditText code = field(activity, "6‑значный код сопряжения", InputType.TYPE_CLASS_NUMBER);
        code.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        form.addView(host); form.addView(pairPort); form.addView(connectPort); form.addView(code);
        TextView status = new TextView(activity);
        status.setPadding(0, pad / 2, 0, 0);
        form.addView(status);
        ScrollView scroll = new ScrollView(activity); scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Сопряжение ADB по Wi‑Fi")
                .setView(scroll).setNegativeButton("Отмена", null).setPositiveButton("Сопрячь", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            String address = host.getText().toString().trim();
            int pp = parsePort(pairPort.getText().toString());
            int cp = parsePort(connectPort.getText().toString());
            String pin = code.getText().toString().trim();
            if (!validAddress(address)) { host.setError("Введите IP телефона"); return; }
            if (pp == 0) { pairPort.setError("Введите порт сопряжения"); return; }
            if (cp == 0) { connectPort.setError("Введите основной порт подключения"); return; }
            if (!pin.matches("[0-9]{6}")) { code.setError("Нужен код из 6 цифр"); return; }
            View button = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
            button.setEnabled(false); dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(false);
            status.setText("Выполняю защищённое сопряжение в локальной сети…");
            new Thread(() -> {
                String error = null;
                String deviceGuid = null;
                try {
                    Path keyPath = activity.getNoBackupFilesDir().toPath().resolve("adbkey");
                    AdbAuthKey identity = AdbAuthKey.loadOrCreate(keyPath);
                    String cert = AdbTlsIdentity.loadOrCreateCertificatePem(keyPath);
                    AdbPairClient.Result result = AdbPairClient.pair(address, pp, pin, identity, cert);
                    if (!result.ok) error = result.message;
                    else deviceGuid = result.deviceGuid;
                } catch (Exception e) {
                    error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                }
                final String failure = error;
                final String pairedGuid = deviceGuid;
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    if (failure == null) {
                        listener.onPaired(address, cp, pairedGuid);
                        dialog.dismiss();
                        new AlertDialog.Builder(activity).setTitle("ADB сопряжён")
                                .setMessage("Телефон и TEYES должны оставаться в одной Wi‑Fi‑сети. Нажмите «Проверить ADB-соединение»; если порт или IP позже изменится, выполните сопряжение снова.")
                                .setPositiveButton("Понятно", null).show();
                    } else {
                        status.setText("Не удалось сопрячь: " + failure);
                        button.setEnabled(true); dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(true);
                    }
                });
            }, "carterminal-adb-pair").start();
        }));
        dialog.show();
    }

    private static EditText field(Activity activity, String hint, int inputType) {
        EditText input = new EditText(activity);
        input.setSingleLine(true); input.setHint(hint); input.setInputType(inputType);
        return input;
    }

    private static int parsePort(String text) {
        try { int value = Integer.parseInt(text.trim()); return value >= 1 && value <= 65535 ? value : 0; }
        catch (Exception invalid) { return 0; }
    }

    private static boolean validAddress(String host) {
        return host != null && host.length() <= 253 && host.matches("[0-9a-fA-F:.%]+");
    }
}
