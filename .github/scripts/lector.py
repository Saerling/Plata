#!/usr/bin/env python3
"""Prueba el lector en un emulador con el APK real: llega un SMS de banco y Plata debe avisar que lo anotó.
Uso: lector.py anterior.apk nueva.apk"""
import subprocess, sys, time

PKG = "com.saerling.plata"
CMP = PKG + "/com.saerling.plata.sys.BankListener"
res = []

def adb(*a, t=120):
    return subprocess.run(["adb", *a], capture_output=True, text=True, timeout=t).stdout

def enlazado():
    d = adb("shell", "dumpsys", "notification")
    i = d.find("Live notification listeners")
    return i >= 0 and PKG in d[i:i + 3000].split("Snoozed")[0]

def paso(nombre, valor):
    """Manda un SMS de banco y espera la notificación de Plata."""
    print("enlazado antes del SMS:", enlazado())
    adb("emu", "sms", "send", "85540", f"Bancolombia: Compraste ${valor},00 en EXITO LAURELES con tu T.Deb *4321")
    ok = False
    for _ in range(20):
        time.sleep(2)
        if f"Pagaste ${valor}" in adb("shell", "dumpsys", "notification", "--noredact").replace("\xa0", "").replace("$ ", "$"):
            ok = True
            break
    res.append(f"{nombre}: {'ANOTADO' if ok else 'NO anotado'} (enlazado: {'sí' if enlazado() else 'no'})")
    print(res[-1], flush=True)
    d = "/data/data/com.saerling.plata"
    print("  lector.xml:", adb("shell", "cat", d + "/shared_prefs/lector.xml").strip()[-400:])
    print("  movimientos:", adb("shell", f"sqlite3 {d}/databases/plata.db 'select amount,ts,account,pending from tx'").strip())
    n = adb("shell", "dumpsys", "notification", "--noredact")
    print("  avisos:", [l.strip()[:200] for l in n.splitlines() if "android.text=" in l or "android.bigText=" in l or "android.title=" in l or "android.messages=" in l][:12])
    print("  errores:", adb("logcat", "-d", "-s", "AndroidRuntime:E")[-1500:], flush=True)
    return ok

def inicio():
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(2)

def abrir():
    adb("shell", "am", "start", "-n", PKG + "/.MainActivity")
    time.sleep(10)
    inicio()

vieja, nueva = sys.argv[1], sys.argv[2]
adb("root")
time.sleep(5)
print(adb("install", vieja, t=300))
adb("shell", "pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS")
adb("shell", "cmd", "notification", "allow_listener", CMP)
abrir()
paso("0.1.39 recién instalada", "11.000")
print(adb("install", "-r", nueva, t=300))
time.sleep(20)
a = paso("Versión nueva encima, sin abrirla", "22.000")
adb("shell", "am", "force-stop", PKG)
time.sleep(3)
paso("Cerrada a la fuerza por el teléfono", "33.000")
abrir()
b = paso("Después de volver a abrirla", "44.000")
ok_perm = CMP.split("/")[1].split(".")[-1] in adb("shell", "settings", "get", "secure", "enabled_notification_listeners")
apagado = "disabledComponents:" in (p := adb("shell", "dumpsys", "package", PKG)) and "BankListener" in p.split("disabledComponents:")[1][:300]
res.append(f"permiso conservado: {'sí' if ok_perm else 'NO'} · componente apagado: {'SÍ' if apagado else 'no'}")
print(res[-1])
open("lector.txt", "w").write("\n".join(res) + "\n")
if not (a and b and ok_perm) or apagado:
    print(adb("shell", "dumpsys", "notification")[-6000:])
    print(adb("logcat", "-d", "-s", "AndroidRuntime:E", "NotificationListeners:*", "ManagedServices:*")[-6000:])
    sys.exit(1)
