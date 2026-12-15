#!/usr/bin/env bash
set -eu
# Usage: bash tools/make_eye_reference.sh destination
mkdir -p "$1"
for mode in HSBS FSBS HTAB; do
  layout=hstack
  target=1920:1080
  if [[ $mode == FSBS ]]; then target=3840:1080; fi
  if [[ $mode == HTAB ]]; then layout=vstack; fi
  ffmpeg -n -loglevel error -f lavfi -i color=c=0x802020:s=1920x1080:r=24:d=12 \
    -f lavfi -i color=c=0x203880:s=1920x1080:r=24:d=12 \
    -filter_complex "[0]drawgrid=w=120:h=120:c=white@0.25,drawtext=text='LEFT 1':x=(w-tw)/2:y=400:fontsize=160:fontcolor=white[l];[1]drawgrid=w=120:h=120:c=white@0.25,drawtext=text='RIGHT 2':x=(w-tw)/2:y=400:fontsize=160:fontcolor=white[r];[l][r]${layout},scale=$target,setsar=1,drawbox=x=0:y=0:w=iw:h=ih:color=white:t=6" \
    -c:v libx264 -threads 3 -preset veryfast -pix_fmt yuv420p -color_trc bt709 -color_primaries bt709 -colorspace bt709 "$1/CineVault-$mode.mp4"
done
