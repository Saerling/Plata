#!/usr/bin/env python3
"""Mide en un emulador lo que gasta cada versión publicada de Plata y le toma fotos con los mismos datos.
Uso: consumo.py v0.1.22 v0.1.30  → consumo/<versión>/*.png y consumo/medidas.json"""
import json, os, re, statistics, subprocess, sys, time, urllib.request, xml.etree.ElementTree as ET

PKG = "com.saerling.plata"
ACT = PKG + "/.MainActivity"
# «rapido» al final: solo arranque y fluidez.
RAPIDO = sys.argv[-1] == "rapido"
if RAPIDO: sys.argv.pop()
DATOS = ["+ salario 2,9M {5}\narriendo 950000 {6}\nmercado exito 142.300 ayer\ncine 64.000 antier",
         "crepes 18.500 ayer\nuber 12.400 ayer\ntostao 5.800 antier\nd1 38.000 antier",
         "almuerzo 14.000\nbus 3.550\ncafe 4.200"]
MES = time.localtime().tm_mon
DATOS = [d.replace("{5}", f"1/{MES}").replace("{6}", f"2/{MES}") for d in DATOS]

def sh(*a, t=120):
    return subprocess.run(["adb", *a], capture_output=True, text=True, timeout=t).stdout

def nodos():
    for _ in range(4):
        sh("shell", "uiautomator", "dump", "/sdcard/u.xml")
        x = sh("shell", "cat", "/sdcard/u.xml")
        try:
            return list(ET.fromstring(x[x.index("<?xml"):]).iter("node"))
        except (ValueError, ET.ParseError):
            time.sleep(1)
    return []

def centro(n):
    a, b, c, d = map(int, re.findall(r"\d+", n.get("bounds")))
    return (a + c) // 2, (b + d) // 2

def toca(*textos, espera=1.5):
    """Toca el primer elemento cuyo texto o descripción empiece por alguno de los textos."""
    for n in nodos():
        for s in (n.get("text") or "", n.get("content-desc") or ""):
            if any(s.startswith(t) for t in textos):
                x, y = centro(n)
                sh("shell", "input", "tap", str(x), str(y))
                time.sleep(espera)
                return True
    print("  no encontré", textos)
    return False

def foto(ruta):
    with open(ruta, "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout)

def pid():
    return sh("shell", "pidof", PKG).strip().split(" ")[0]

def cpu_ms():
    p = pid()
    if not p:
        return None
    campos = sh("shell", "cat", f"/proc/{p}/stat").rsplit(")", 1)[-1].split()
    return (int(campos[11]) + int(campos[12])) * 10

def cpu_en(seg):
    a = cpu_ms(); time.sleep(seg); b = cpu_ms()
    return None if a is None or b is None else b - a

def pss():
    o = sh("shell", "dumpsys", "meminfo", PKG)
    r = {}
    for k, rx in {"total": r"TOTAL PSS:\s+(\d+)", "java": r"Java Heap:\s+(\d+)", "nativa": r"Native Heap:\s+(\d+)", "codigo": r"Code:\s+(\d+)", "graficos": r"Graphics:\s+(\d+)"}.items():
        m = re.search(rx, o)
        r[k] = round(int(m.group(1)) / 1024, 1) if m else None
    return r

def desliza(arriba=True, ms=250):
    a, b = ("1700", "700") if arriba else ("700", "1700")
    sh("shell", "input", "swipe", "540", a, "540", b, str(ms))

def cuadros(pasos, a=700, b=1700):
    sh("shell", "dumpsys", "gfxinfo", PKG, "reset")
    for arriba in pasos:
        y, z = (b, a) if arriba else (a, b)
        sh("shell", "input", "swipe", "540", str(y), "540", str(z), "250"); time.sleep(0.8)
    g = sh("shell", "dumpsys", "gfxinfo", PKG)
    return {k: int((re.search(rx, g) or [None, 0])[1]) for k, rx in {"total": r"Total frames rendered: (\d+)", "p50": r"50th percentile: (\d+)ms", "p90": r"90th percentile: (\d+)ms"}.items()}

def apk_de(tag):
    num = tag.lstrip("v")
    apk = f"Plata-{num}.apk"
    if not os.path.exists(apk):
        urllib.request.urlretrieve(f"https://github.com/Saerling/Plata/releases/download/{tag}/{apk}", apk)
    return apk

def llena():
    for d in DATOS:
        subprocess.run(["adb", "shell", "am start -W -a android.intent.action.SEND -t text/plain -n " + ACT + " --es android.intent.extra.TEXT \"$(printf '%b' '" + d.replace("\n", "\\n") + "')\""], timeout=60)
        time.sleep(3)
        if not toca("Agregar 4", "Agregar 3", "Agregar 2"):
            sh("shell", "input", "keyevent", "4"); time.sleep(1)
            toca("Agregar 4", "Agregar 3", "Agregar 2")
        time.sleep(2)

def encima(vieja, nueva, dir_):
    """Instala la nueva sobre la vieja con datos y revisa que sigan ahí."""
    sh("uninstall", PKG); sh("install", apk_de(vieja), t=300)
    sh("shell", "am", "start", "-W", "-n", ACT); time.sleep(5); toca("Ahora no", espera=3); llena()
    sh("shell", "am", "force-stop", PKG); sh("shell", "logcat", "-c")
    ok = "Success" in sh("install", "-r", apk_de(nueva), t=300)
    ver = re.search(r"versionName=(\S+)", sh("shell", "dumpsys", "package", PKG))
    sh("shell", "am", "start", "-W", "-n", ACT); time.sleep(7); toca("Buscar", espera=2.5); foto(f"{dir_}/encima-de-{vieja}.png")
    t = " ".join((n.get("text") or "") for n in nodos())
    return {"instalo": ok, "version": ver and ver.group(1), "movimientos": (re.search(r"(\d+) MOVIMIENTOS", t) or [None, None])[1], "cierres": sh("shell", "logcat", "-d", "-s", "AndroidRuntime:E").count("FATAL EXCEPTION")}

def mide(tag, dir_):
    os.makedirs(dir_, exist_ok=True)
    apk = apk_de(tag)
    r = {"apk_kb": round(os.path.getsize(apk) / 1024)}
    sh("uninstall", PKG)
    print(sh("install", "-r", apk, t=300))
    sh("shell", "am", "start", "-W", "-n", ACT); time.sleep(6)
    foto(f"{dir_}/00-bienvenida.png")
    toca("Ahora no", espera=3)
    llena()
    # Arranque en frío.
    t = []
    for _ in range(2 if RAPIDO else 8):
        sh("shell", "am", "force-stop", PKG); time.sleep(2)
        m = re.search(r"TotalTime: (\d+)", sh("shell", "am", "start", "-W", "-n", ACT))
        if m: t.append(int(m.group(1)))
        time.sleep(3)
    r["arranque_ms"] = {"mediana": statistics.median(t), "todos": t} if t else None
    time.sleep(8)
    r["memoria_mb_abierta"] = pss()
    foto(f"{dir_}/01-inicio.png")
    if not RAPIDO: r["cpu_ms_quieta_30s"] = cpu_en(30)
    # Fluidez: primero desde lo alto del inicio, luego solo por la lista.
    r["cuadros_inicio"] = cuadros([True, True, False, False] * 3)
    for _ in range(3): desliza(); time.sleep(0.8)
    r["cuadros_lista"] = cuadros([False, True] * 6, 900, 1500)
    if RAPIDO: return r
    # Fotos de cada pantalla.
    sh("shell", "am", "force-stop", PKG); time.sleep(1); sh("shell", "am", "start", "-W", "-n", ACT); time.sleep(4)
    for i in range(1, 4):
        desliza(); time.sleep(1.5); foto(f"{dir_}/01-inicio-{i}.png")
    for i, (n, d) in enumerate([("plan", "Plan"), ("datos", "Estadísticas"), ("buscar", "Buscar")], 2):
        toca(d, espera=2.5); foto(f"{dir_}/0{i}-{n}.png")
        desliza(); time.sleep(1.5); foto(f"{dir_}/0{i}-{n}-2.png")
    r["memoria_mb_tras_uso"] = pss()
    # En segundo plano, con el lector de avisos encendido.
    sh("shell", "cmd", "notification", "allow_listener", PKG + "/" + PKG + ".sys.BankListener"); time.sleep(3)
    sh("shell", "input", "keyevent", "3"); time.sleep(20)
    r["memoria_mb_fondo"] = pss()
    r["cpu_ms_fondo_60s"] = cpu_en(60)
    r["alarmas"] = len(re.findall(r"^\s+(?:RTC|ELAPSED)\S* #\d+: Alarm\{.*" + re.escape(PKG), sh("shell", "dumpsys", "alarm"), re.M))
    r["trabajos"] = len(re.findall(r"^\s+JOB .*" + re.escape(PKG), sh("shell", "dumpsys", "jobscheduler"), re.M))
    r["servicios"] = sorted(set(re.findall(re.escape(PKG) + r"/(\.\S+?)[} ]", sh("shell", "dumpsys", "activity", "services", PKG))))
    # Lector solo: el proceso que Android despierta sin haber abierto la app.
    lector = PKG + "/" + PKG + ".sys.BankListener"
    sh("shell", "cmd", "notification", "disallow_listener", lector); sh("shell", "am", "force-stop", PKG); time.sleep(2)
    sh("shell", "cmd", "notification", "allow_listener", lector); time.sleep(20)
    r["memoria_mb_solo_lector"] = pss() if pid() else None
    errores = sh("shell", "logcat", "-d", "-s", "AndroidRuntime:E")
    r["cierres"] = errores.count("FATAL EXCEPTION")
    if r["cierres"]: open(f"{dir_}/cierres.txt", "w").write(errores)
    sh("shell", "logcat", "-c")
    return r

def gesto(tag):
    """Graba el primer deslizamiento tras abrir, con distintas esperas."""
    os.makedirs("consumo/gesto", exist_ok=True)
    sh("uninstall", PKG); sh("install", apk_de(tag), t=300)
    sh("shell", "am", "start", "-W", "-n", ACT); time.sleep(5); toca("Ahora no", espera=3); llena()
    for i, seg in enumerate((2, 4, 9)):
        sh("shell", "am", "force-stop", PKG); time.sleep(2)
        sh("shell", "am", "start", "-W", "-n", ACT); time.sleep(seg)
        rec = subprocess.Popen(["adb", "shell", "screenrecord", "--time-limit", "6", "--size", "360x800", f"/sdcard/g{i}.mp4"]); time.sleep(1.5)
        desliza(); rec.wait(); time.sleep(1)
        foto(f"consumo/gesto/{seg}s.png"); sh("pull", f"/sdcard/g{i}.mp4", f"consumo/gesto/{seg}s.mp4")

if __name__ == "__main__":
    if sys.argv[1] == "gesto":
        gesto(sys.argv[2]); sys.exit()
    sal = {}
    for tag in sys.argv[1:]:
        print("==", tag)
        sal[tag] = mide(tag, f"consumo/{tag}")
        json.dump(sal, open("consumo/medidas.json", "w"), indent=1, ensure_ascii=False)
    if len(sys.argv) > 2 and not RAPIDO:
        sal["encima"] = encima(sys.argv[1], sys.argv[2], f"consumo/{sys.argv[2]}")
        json.dump(sal, open("consumo/medidas.json", "w"), indent=1, ensure_ascii=False)
    print(json.dumps(sal, indent=1, ensure_ascii=False))
