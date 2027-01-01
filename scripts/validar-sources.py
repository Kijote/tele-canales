import concurrent.futures
import json
import os
import pathlib
import re
import subprocess
import time

DURATION = 120
OUT = pathlib.Path("informes-sources")
OUT.mkdir(exist_ok=True)
catalog = json.loads(pathlib.Path("catalogo/canales.json").read_text())
sources = [(r["id"], r["nombre"], "radio", r["url"], {}) for r in catalog["radios"]]
for c in catalog["canales"]:
    for i, f in enumerate(c["fuentes"]):
        url = f.get("url") or f.get("pagina") or "https://www.youtube.com/channel/" + f["canal"] + "/live"
        sources.append((c["id"] + "-" + str(i), c["nombre"], f["tipo"], url, f))

def test(source):
    key, name, kind, url, config = source
    result = dict(id=key, nombre=name, tipo=kind, url=url, estado="FAIL")
    start = time.monotonic()
    log = ""
    try:
        resolved = url
        if config.get("pagina") and config.get("patron"):
            import urllib.request
            try:
                with urllib.request.urlopen(urllib.request.Request(config["pagina"], headers={"User-Agent": "Mozilla/5.0"}), timeout=15) as response:
                    body = response.read(4000000).decode("utf-8", errors="replace")
                match = re.search(config["patron"], body)
                if not match:
                    raise ValueError("No se encontró playlist dinámica")
                resolved = match.group(1).replace("\\/", "/")
            except Exception as e:
                if not config.get("url"):
                    raise
                result["resolution_warning"] = str(e)
        if kind == "youtube":
            p = subprocess.run(["yt-dlp", "--js-runtimes", "node", "--no-playlist", "-f", "best[protocol^=m3u8]/best", "-g", url],
                               capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=60, check=True)
            resolved = p.stdout.strip().splitlines()[0]
        cmd = ["ffmpeg", "-hide_banner", "-nostdin", "-loglevel", "info",
               "-rw_timeout", "15000000", "-i", resolved, "-t", str(DURATION),
               "-progress", "pipe:1", "-nostats"]
        if kind == "radio":
            cmd += ["-map", "0:a:0", "-vn", "-af", "silencedetect=n=-50dB:d=5"]
        else:
            cmd += ["-map", "0:v:0", "-map", "0:a:0?", "-vf", "freezedetect=n=-60dB:d=10", "-af", "silencedetect=n=-50dB:d=5"]
        cmd += ["-f", "null", "-"]
        p = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=210)
        log = p.stderr.replace(resolved, url)
        times = [int(v) / 1000000 for v in re.findall(r"^out_time_us=(\d+)$", p.stdout, re.M)]
        seconds = max(times, default=0)
        anomalies = re.findall(r"(?:silence_start|freeze_start):[^\n]+", log)
        result.update(decoded_seconds=seconds, exit_code=p.returncode,
                      anomalies=anomalies, streams=[l.strip() for l in log.splitlines() if "Stream #" in l],
                      format=next((l.strip() for l in log.splitlines() if l.startswith("Input #")), "unknown"))
        if p.returncode:
            result["error"] = log[-4000:]
        result["estado"] = "FAIL" if p.returncode or seconds < DURATION - 2 else ("WARN" if anomalies or result.get("resolution_warning") else "PASS")
    except subprocess.CalledProcessError as e:
        log = (e.stderr or '').replace(resolved, url)
        result['error'] = log[-4000:] or str(e)
    except subprocess.TimeoutExpired:
        result["error"] = "Timeout de resolución o decodificación"
    except Exception as e:
        result["error"] = type(e).__name__ + ": " + str(e)
    result["elapsed_seconds"] = round(time.monotonic() - start, 2)
    (OUT / (key + ".log")).write_text(log)
    print(name, kind, result["estado"], result.get("decoded_seconds", 0), result.get("error", "")[:500], flush=True)
    return result

with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
    results = list(pool.map(test, sources))
(OUT / "resultados.json").write_text(json.dumps(results, ensure_ascii=False, indent=2))
summary = ["# Validación de sources", "", "| Fuente | Estado | Segundos decodificados | Alertas |", "|---|---|---:|---:|"]
for r in results:
    summary.append(f"| {r['nombre']} | {r['estado']} | {r.get('decoded_seconds', 0):.1f} | {len(r.get('anomalies', []))} |")
report = "\n".join(summary) + "\n"
(OUT / "resumen.md").write_text(report)
if os.getenv("GITHUB_STEP_SUMMARY"):
    with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as f:
        f.write(report)
raise SystemExit(int(not results or any(r["estado"] == "FAIL" for r in results)))
