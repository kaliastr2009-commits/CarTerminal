package com.carterminal.common;
import android.content.Context;
public final class UpdateStatus {
    public static String describe(Context context,String apkName){
        try{
            String prefix="Установленная версия: "+UpdateVerifier.installedVersion(context)+"\n";
            switch(UpdateRecovery.recover(context,apkName)){
                case IDLE:return prefix+"Ожидание обновлений";
                case READY:return prefix+"Обновление готово";
                case INSTALLING:return prefix+"Выполняется установка";
                case INSTALLED:return prefix+"Обновление установлено";
                case RETRY_REQUIRED:return prefix+"Требуется повторная загрузка";
                default:return prefix;
            }
        }catch(Exception e){return "Не удалось проверить состояние обновления";}
    }
}
