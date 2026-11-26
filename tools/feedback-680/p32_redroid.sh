#!/usr/bin/env bash
# feedback-680 P32.3: start / stop a redroid container (x86_64 Android with ARM translation) in WSL.
#
# Runs inside WSL (Ubuntu) on a kernel with binder / binderfs and DMA-BUF heaps (the stock WSL2 kernel has
# neither; see the board notes feedback-680/wsl-kernel/README.md). From Windows, through the WSL gate:
#   D:/idea-projects/.claude/tools/wsl.sh -d Ubuntu-24.04 --exec bash <path of this file inside WSL> <command>
# The worker's WSL cannot see this machine's D: drive, so copy this file (with LF line endings; a checkout
# with core.autocrlf=true has CRLF, strip it with `sed -i 's/\r$//'`) into the session scratchpad first.
#
# Commands:
#   check                 kernel check: binder in /proc/filesystems, binderfs mountable (in a user namespace,
#                         no root needed), /dev/dma_heap/system
#   start [options]       start the container in the background
#       --order x86|arm   ABI list order: x86 = the image default (x86_64,arm64-v8a),
#                         arm = arm64-v8a,x86_64 (overrides ro.product.cpu.abilist and abilist64 at boot)
#       --image IMAGE     default redroid/redroid:12.0.0_64only-latest
#   wait [seconds]        wait for sys.boot_completed (default 600 s), then print the adb serial
#   serial                print <container ip>:5555
#   adb ARGS...           run adb against the container
#   status                container state, image size, memory use
#   stop                  stop and remove the container and its data volume, stop the private adb server
#
# Environment: REDROID_NAME (container name, default f680-redroid), ADB (adb binary; default
# ~/f680-p32/platform-tools/adb if present, else adb from PATH), ANDROID_ADB_SERVER_PORT (default 15037).
#
# No port is published: the WSL on the build worker uses mirrored networking, where a published port is
# also taken on Windows, and the emulators there use 5554 - 5998. adb connects to the container's bridge
# address from inside WSL instead, through its own adb server on port 15037 (not 5037) for the same reason.
# The container only runs while started: stop removes it, so it uses no CPU or memory afterwards; the
# image stays until `docker image rm`.
set -euo pipefail

NAME="${REDROID_NAME:-f680-redroid}"
DEFAULT_IMAGE="redroid/redroid:12.0.0_64only-latest"
export ANDROID_ADB_SERVER_PORT="${ANDROID_ADB_SERVER_PORT:-15037}"
if [ -z "${ADB:-}" ]; then
  if [ -x "$HOME/f680-p32/platform-tools/adb" ]; then ADB="$HOME/f680-p32/platform-tools/adb"; else ADB="adb"; fi
fi

die() { echo "error: $*" >&2; exit 1; }

container_ip() {
  docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$NAME" 2>/dev/null || true
}

serial() {
  local ip
  ip="$(container_ip)"
  [ -n "$ip" ] || die "container $NAME is not running"
  echo "$ip:5555"
}

cmd_check() {
  local failures=0 mnt devices
  echo "kernel: $(uname -r)"
  if grep -qw binder /proc/filesystems; then
    echo "binder in /proc/filesystems: PASS"
  else
    echo "binder in /proc/filesystems: FAIL"; failures=$((failures + 1))
  fi
  if [ -e /dev/dma_heap/system ]; then
    echo "/dev/dma_heap/system: PASS"
  else
    echo "/dev/dma_heap/system: FAIL"; failures=$((failures + 1))
  fi
  # binderfs can be mounted in a user namespace, so no root is needed; the mount ends with the namespace.
  mnt="$(mktemp -d)"
  devices="$(unshare --user --map-root-user --mount sh -c     "mount -t binder binder '$mnt' && ls '$mnt' | tr '
' ' '" 2>&1 || true)"
  rmdir "$mnt" 2>/dev/null || true
  if echo "$devices" | grep -qw binder && echo "$devices" | grep -qw hwbinder && echo "$devices" | grep -qw vndbinder; then
    echo "binderfs mount: PASS ($devices)"
  else
    echo "binderfs mount: FAIL ($devices)"; failures=$((failures + 1))
  fi
  return "$failures"
}

cmd_start() {
  local order=x86 image="$DEFAULT_IMAGE"
  while [ $# -gt 0 ]; do
    case "$1" in
      --order) order="$2"; shift 2 ;;
      --image) image="$2"; shift 2 ;;
      *) die "unknown option $1" ;;
    esac
  done
  local props=()
  case "$order" in
    x86) ;;
    arm) props=(ro.product.cpu.abilist=arm64-v8a,x86_64 ro.product.cpu.abilist64=arm64-v8a,x86_64) ;;
    *) die "--order must be x86 or arm" ;;
  esac
  if docker inspect "$NAME" >/dev/null 2>&1; then
    die "container $NAME already exists; run stop first"
  fi
  docker run -itd --rm --privileged --name "$NAME" -v "$NAME-data:/data" "$image" \
    androidboot.use_memfd=1 "${props[@]}" >/dev/null
  echo "started $NAME: image $image, ABI order $order, adb serial $(serial)"
}

cmd_wait() {
  local timeout="${1:-600}" target start now
  target="$(serial)"
  start="$(date +%s)"
  while :; do
    "$ADB" connect "$target" >/dev/null 2>&1 || true
    if [ "$("$ADB" -s "$target" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then
      echo "boot completed after $(( $(date +%s) - start )) s: $target"
      return 0
    fi
    now="$(date +%s)"
    if [ $((now - start)) -ge "$timeout" ]; then
      echo "boot not completed within $timeout s; last container log lines:"
      docker logs --tail 30 "$NAME" 2>&1 || true
      return 1
    fi
    sleep 5
  done
}

cmd_status() {
  docker ps -a --filter "name=^/$NAME\$" --format 'container {{.Names}}: {{.Status}} ({{.Image}})'
  docker stats --no-stream --format 'cpu {{.CPUPerc}}, memory {{.MemUsage}}' "$NAME" 2>/dev/null || true
  docker image ls redroid/redroid --format 'image {{.Repository}}:{{.Tag}} {{.Size}}'
}

cmd_stop() {
  local ip
  ip="$(container_ip)"
  if [ -n "$ip" ]; then
    "$ADB" disconnect "$ip:5555" >/dev/null 2>&1 || true
  fi
  docker stop -t 20 "$NAME" >/dev/null 2>&1 || true
  for _ in $(seq 1 30); do
    docker inspect "$NAME" >/dev/null 2>&1 || break
    sleep 1
  done
  docker rm -f "$NAME" >/dev/null 2>&1 || true
  docker volume rm "$NAME-data" >/dev/null 2>&1 || true
  "$ADB" kill-server >/dev/null 2>&1 || true
  if docker inspect "$NAME" >/dev/null 2>&1; then die "container $NAME still exists"; fi
  echo "stopped $NAME (container and data volume removed)"
}

command="${1:-}"
[ $# -gt 0 ] && shift
case "$command" in
  check) cmd_check "$@" ;;
  start) cmd_start "$@" ;;
  wait) cmd_wait "$@" ;;
  serial) serial ;;
  adb) "$ADB" -s "$(serial)" "$@" ;;
  status) cmd_status ;;
  stop) cmd_stop ;;
  *) sed -n "2,24p" "$0"; exit 2 ;;
esac
