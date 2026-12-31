#!/usr/bin/env python3
"""Static public-fixture smoke; never executes or publishes an APK."""
import json
import os
from pathlib import Path
import select
import subprocess
import sys
import time
import tempfile

lab = Path(sys.argv[1]).resolve()
native = "--native" in sys.argv[2:]
ev = lab / "evidence"
rea = str(lab / "rea-local")
apk = str(lab / "fixtures/ApiDemos-release.apk")
digest = "14b40d24c4f129bb1b06dcdf8670c101cc1f55b89cacda4a8e3875e83f7883e8"

def query(name, *args):
    data = subprocess.check_output([rea, *args, "--json"], timeout=240)
    (ev / (name + ".json")).write_bytes(data)
    res = json.loads(data)
    if res.get("error"):
        raise RuntimeError(res["error"])
    return res

assert query("jadx-doctor", "doctor", "--provider", "jadx")["healthy"]
assert query("apktool-doctor", "inspect-apktool-client")["provider"]["version"] == "3.0.3"
inv = query("apk-inventory", "inspect-android-package", apk, "--detail", "complete")
assert inv["subject"]["identity"]["sha256"] == digest
assert inv["normalized_result"]["package_name"] == "io.appium.android.apis"
assert inv["normalized_result"]["class_count"] > 0
method = query("apk-method", "inspect-android-method", apk, "io.appium.android.apis.ApiDemos", "onCreate", "--detail", "complete")
assert method["normalized_result"]["body_status"] == "available" and not method["normalized_result"]["fell_back"]
resources = query("apk-resources", "decode-android-resources", apk, "--string-limit", "20")
assert resources["summary"]["subject"]["identity"]["sha256"] == digest
print("REA/JADX/APKTool public APK smoke PASS")
with (ev / "mcp-stderr.log").open("w") as log:
    p = subprocess.Popen([rea, "mcp"], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=log)
    def send(message):
        p.stdin.write((json.dumps(message)+"\n").encode())
        p.stdin.flush()
    def receive(i):
        end=time.monotonic()+60
        while time.monotonic()<end:
            if not select.select([p.stdout], [], [], max(0,end-time.monotonic()))[0]: break
            line=p.stdout.readline()
            if not line: break
            result=json.loads(line)
            if result.get("id")==i: return result
        raise RuntimeError("no matching MCP reply")
    try:
        send({"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05","capabilities":{},"clientInfo":{"name":"CineVault smoke","version":"1"}}})
        init=receive(1)
        assert init["result"]["serverInfo"]["version"]=="7.2.0"
        send({"jsonrpc":"2.0","method":"notifications/initialized"})
        send({"jsonrpc":"2.0","id":2,"method":"tools/list","params":{}})
        names=[t["name"] for t in receive(2)["result"]["tools"]]
        assert {"inspect_android_package","inspect_apktool_client"} <= set(names)
        send({"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"inspect_apktool_client","arguments":{}}})
        call=receive(3)
        assert "result" in call and not call["result"].get("isError")
        print("MCP stdio smoke PASS:",len(names),"tools")
    finally:
        p.stdin.close()
        try: p.wait(timeout=10)
        except subprocess.TimeoutExpired: p.terminate(); p.wait(timeout=5)
if native:
    assert query("ghidra-doctor", "doctor", "--provider", "ghidra")["healthy"]
    base=Path(__file__).resolve().parent
    elf=lab/"fixtures/native_fixture"
    subprocess.run(["gcc","-g","-O0","-o",str(elf),str(base/"native_fixture.c")], check=True)
    jdk=lab/"providers/jdk-25"
    env=dict(os.environ, JAVA_HOME=str(jdk), PATH=str(jdk/"bin")+":"+os.environ["PATH"], HOME=str(lab/"home"), XDG_CONFIG_HOME=str(lab/"home/config"), XDG_CACHE_HOME=str(lab/"home/cache"))
    # Ghidra forbids dot-prefixed project path elements; use a private, ephemeral project.
    with tempfile.TemporaryDirectory(prefix="cv-ghidra-") as project, (ev/"ghidra-standalone.log").open("w") as log:
        subprocess.run([str(lab/"providers/ghidra_12.2_PUBLIC/support/analyzeHeadless"),str(project),"CVSmoke","-import",str(elf),"-scriptPath",str(base),"-postScript","CvSmoke.java","-readOnly","-deleteProject"],env=env,stdout=log,stderr=subprocess.STDOUT,timeout=180,check=True)
    assert "CV_SMOKE_PASS" in (ev/"ghidra-standalone.log").read_text()
    print("Ghidra standalone native smoke PASS; REA bridge not certified by this test")
