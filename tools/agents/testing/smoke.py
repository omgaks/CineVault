#!/usr/bin/env python3
"""Offline testing-lab smoke. No device connection, emulator start, cloud upload or APK."""
import argparse
import json
import os
from pathlib import Path
import re
import select
import subprocess
import time

base = Path(__file__).resolve().parent
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("lab", type=Path)
parser.add_argument("--without-adb", action="store_true")
args = parser.parse_args()
lab = args.lab.resolve()
evidence = lab / "evidence"
evidence.mkdir(exist_ok=True)
maestro = str(lab / "providers/maestro/bin/maestro")
tp = str(lab / "providers/perfetto/linux-amd64/trace_processor_shell")
adb = str(lab / "providers/platform-tools/adb")
env = dict(os.environ, HOME=str(lab/"home"), XDG_CONFIG_HOME=str(lab/"home/config"),
           XDG_CACHE_HOME=str(lab/"home/cache"), MAESTRO_CLI_NO_ANALYTICS="true",
           MAESTRO_CLI_ANALYSIS_NOTIFICATION_DISABLED="true", MAESTRO_DISABLE_UPDATE_CHECK="true",
           PATH=str(lab/"providers/platform-tools")+":"+os.environ["PATH"],
           ANDROID_HOME=str(lab/"providers"))

def check(name, args, expected_code=0):
    result=subprocess.run(args, env=env, text=True, capture_output=True, timeout=60)
    (evidence/(name+".log")).write_text(result.stdout+result.stderr)
    assert result.returncode==expected_code, (name,result.returncode,result.stderr)
    return result.stdout+result.stderr

assert "2.14.0" in check("maestro-version",[maestro,"--version"])
if args.without_adb:
    (evidence/"adb-version.log").write_text("SKIP: explicitly omitted; no device validation.\n")
else:
    assert "37.0.3" in check("adb-version",[adb,"version"])
assert "v60.0" in check("perfetto-version",[tp,"--version"])
assert "0 with errors" in check("maestro-valid",[maestro,"check-syntax",str(base/"maestro-valid.yaml")])
assert "invalid-command" in check("maestro-invalid",[maestro,"check-syntax",str(base/"maestro-invalid.yaml")],1)
sql="SELECT COUNT(*) AS frames, ROUND(AVG(dur)/1e6,3) AS avg_ms, MAX(dur)/1e6 AS max_ms, SUM(CASE WHEN dur>16666667 THEN 1 ELSE 0 END) AS over_60hz_budget FROM slice WHERE name='cv.frame';"
out=check("perfetto-query",[tp,"query","--quiet",str(base/"frame-trace.json"),sql])
assert re.search(r"\|\s*3\s*\|\s*13\.333\s*\|\s*20\.0\s*\|\s*1\s*\|",out),out
print("Maestro valid/invalid syntax and Perfetto synthetic SQL smoke PASS; ADB " + ("SKIPPED" if args.without_adb else "version PASS"))

with (evidence/"maestro-mcp-stderr.log").open("w") as log:
    p=subprocess.Popen([maestro,"mcp","--no-viewer","--working-dir",str(lab/"fixtures")],
                       stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=log,env=env)
    def send(msg):
        p.stdin.write((json.dumps(msg)+"\n").encode())
        p.stdin.flush()
    def receive(i):
        end=time.monotonic()+30
        while time.monotonic()<end:
            if not select.select([p.stdout],[],[],max(0,end-time.monotonic()))[0]: break
            line=p.stdout.readline()
            if not line: break
            try: item=json.loads(line)
            except ValueError: continue
            if item.get("id")==i: return item
        raise RuntimeError("no matching MCP reply")
    try:
        send({"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05","capabilities":{},"clientInfo":{"name":"CineVault smoke","version":"1"}}})
        init=receive(1)
        assert "result" in init
        send({"jsonrpc":"2.0","method":"notifications/initialized"})
        send({"jsonrpc":"2.0","id":2,"method":"tools/list","params":{}})
        names=[t["name"] for t in receive(2)["result"]["tools"]]
        assert {"list_devices","run","inspect_screen"} <= set(names)
        (evidence/"maestro-mcp-smoke.json").write_text(json.dumps({"initialize":init,"tools":names},indent=2))
        print("Maestro MCP stdio initialize/list PASS:",len(names),"tools; no device/cloud operations invoked")
    finally:
        p.stdin.close()
        try: p.wait(timeout=5)
        except subprocess.TimeoutExpired: p.terminate(); p.wait(timeout=5)
