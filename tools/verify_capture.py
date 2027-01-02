"""Offline QA for a short, owner-authorized local CineVault SDR calibration capture.

Requires ffprobe and ffmpeg on PATH. No network, no source writes. No optical verdict.
--eyes explicitly identifies a packed side-by-side master, never guessed from width.
"""
import argparse
import json
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory

def require(ok, why):
    if not ok:
        raise ValueError(why)

def invoke(tool, source, *args):
    return subprocess.run([tool, "-v", "error", "-protocol_whitelist", "file", "-f", "mov",
                           "-i", str(source), *args], stdout=subprocess.PIPE,
                          stderr=subprocess.DEVNULL, timeout=180, check=True).stdout

def inspect(path):
    require(path.is_file() and 0 < path.stat().st_size < 512 * 1024**2, "Invalid file or size")
    data = json.loads(invoke("ffprobe", path, "-show_entries",
        "stream=codec_name,width,height,color_transfer,duration,channels,index:packet=stream_index,pts_time,data_hash",
        "-show_data_hash", "sha256", "-of", "json"))
    streams = data["streams"]
    require(len(streams) == 2 and {s["codec_name"] for s in streams} == {"h264","aac"}, "Expected one H264 and one AAC stream")
    video, audio = sorted(streams, key=lambda s: s["codec_name"], reverse=True)
    require(video.get("color_transfer") in (None, "bt709", "smpte170m"), "Unsupported transfer")
    require(0 < video["width"] <= 3840 and 0 < video["height"] <= 1080, "Unexpected output size")
    require(audio["channels"] in (1,2), "Unexpected channel count")
    result = []
    for stream in (video, audio):
        require(0 < float(stream["duration"]) <= 92, "Unexpected duration")
        packets = [p for p in data["packets"] if p["stream_index"] == stream["index"]]
        times = sorted(float(p["pts_time"]) for p in packets)
        require(len(times)>1 and all(0 < b-a < 0.15 for a,b in zip(times,times[1:])), "Discontinuous packet clock")
        result.append(times)
    for end in (0,-1):
        require(abs(result[0][end]-result[1][end]) <= .12, "Audio/video boundary mismatch")
    invoke("ffmpeg", path, "-map", "0:v", "-map", "0:a", "-xerror", "-f", "null", "-")
    return video["width"], video["height"], result, [p["data_hash"] for p in packets]

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("master", type=Path)
    parser.add_argument("--eyes", choices=["half","full"])
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    src = args.master.resolve(strict=True)
    width,height,pts,audio = inspect(src)
    print("Decoded", width, height, "video frames", len(pts[0]), "AAC packets", len(audio))
    if not args.eyes:
        return
    require(args.output and not args.output.exists() and not args.output.is_symlink(), "Supply a new directory")
    require(width % 4 == 0 and height % 2 == 0, "Requires even per-eye dimensions")
    target = width if args.eyes == "half" else width//2
    with TemporaryDirectory(dir=args.output.parent) as scratch:
        for name,x in (("left",0), ("right",width//2)):
            dst = Path(scratch)/(name+".mp4")
            invoke("ffmpeg", src, "-n", "-map", "0:v", "-map", "0:a", "-map_metadata", "-1",
                   "-vf", f"crop={width//2}:{height}:{x}:0,scale={target}:{height},setsar=1",
                   "-fps_mode", "passthrough", "-enc_time_base", "1:90000",
                   "-c:v", "libx264", "-threads", "2", "-preset", "veryfast", "-crf", "16",
                   "-bf", "0", "-c:a", "copy", str(dst))
            w,h,out,packets = inspect(dst)
            require((w,h) == (target,height) and packets == audio, "Eye geometry or audio changed")
            for a,b in zip(pts,out):
                require(len(a)==len(b) and all(abs(t-u)<.001 for t,u in zip(a,b)), "Eye timeline changed")
        args.output.mkdir(mode=0o700)
        for item in Path(scratch).iterdir():
            item.rename(args.output/item.name)
        print("Both eyes decoded. Audio packets identical, timeline deviation below 1 ms.")

if __name__ == "__main__":
    main()
