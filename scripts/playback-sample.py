"""Collect allowlisted numerical metrics at elapsed minutes 0/10/20/30.
Use ANDROID_SERIAL with multiple devices. No raw dumps or device identifiers saved.
"""
import csv
import datetime
import re
import subprocess
import sys
import time


def numbers(text, patterns):
    result = []
    for pattern in patterns:
        match = re.search(pattern, text, re.MULTILINE)
        result.append(int(match[1]) if match else "")
    return result


def read(*args):
    try:
        return subprocess.run(["adb", "shell", "dumpsys", *args], check=True,
                              stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
                              text=True, timeout=15).stdout
    except (subprocess.CalledProcessError, subprocess.TimeoutExpired):
        return ""


def sample():
    battery = numbers(read("battery"), [r"^\s*level:\s*(\d+)", r"^\s*temperature:\s*(-?\d+)",
                                        r"^\s*Charge counter:\s*(\d+)"])
    pss = numbers(read("meminfo", "com.sole.cinevault"), [r"TOTAL PSS:\s*(\d+)"])
    thermal = numbers(read("thermalservice"), [r"Thermal Status:\s*(\d+)"])
    return battery + pss + thermal


if __name__ == "__main__":
    writer = csv.writer(sys.stdout)
    writer.writerow(["utc", "elapsed_s", "battery_level", "temp_tenths_c",
                     "charge_uah", "app_pss_kb", "thermal_status"])
    start = time.monotonic()
    for minute in (0, 10, 20, 30):
        time.sleep(max(0, start + minute * 60 - time.monotonic()))
        writer.writerow([datetime.datetime.now(datetime.timezone.utc).isoformat(),
                         round(time.monotonic() - start), *sample()])
        sys.stdout.flush()
