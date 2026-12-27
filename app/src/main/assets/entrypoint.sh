#!/system/bin/sh
# Universal Offline Alpine + Termux proot entrypoint for Starfish4a (Android 7 - 16)

if [ -z "$1" ] || [ -z "$2" ]; then
    echo "Usage: <user> <command>"
    exit 1
fi

BASE_DIR="$PWD"
ROOTFS_DIR="$BASE_DIR/bootstrap"
PROOT_BIN="$NATIVE_LIB_DIR/libproot.so"

export PROOT_TMP_DIR="$BASE_DIR/tmp"
export PROOT_L2S_DIR="$ROOTFS_DIR/.proot.meta"
export PROOT_LOADER="$NATIVE_LIB_DIR/libproot-loader.so"
export PROOT_NO_SECCOMP=1
SHM_DIR="$BASE_DIR/shm"

mkdir -p "$PROOT_TMP_DIR"
mkdir -p "$PROOT_L2S_DIR"
mkdir -p "$SHM_DIR"

if [ "$1" = "root" ]; then
    GUEST_USER="root"
    GUEST_HOME="/root"
    OP="-0"
else
    GUEST_USER="$1"
    GUEST_HOME="/home/$1"
    OP="-0"
fi

shift

# Only bind host system directories that exist on this Android version (e.g. /apex is Android 10+)
SYS_BINDS=""
for dir in /storage /system /vendor /apex; do
    if [ -d "$dir" ]; then
        SYS_BINDS="$SYS_BINDS -b $dir"
    fi
done

PROOT_LD_PATH="$NATIVE_LIB_DIR"
unset TMPDIR
unset LD_PRELOAD

LD_LIBRARY_PATH="$PROOT_LD_PATH" exec "$PROOT_BIN" \
    -r "$ROOTFS_DIR" \
    $OP \
    -b /dev \
    -b "$SHM_DIR:/dev/shm" \
    -b /proc \
    -b /sys \
    $SYS_BINDS \
    -b "$BASE_DIR/fake_proc_stat:/proc/stat" \
    $EXTRA_BIND \
    -L \
    --link2symlink \
    -w "$GUEST_HOME" \
    /usr/bin/env -i \
    HOME="$GUEST_HOME" \
    USER="$GUEST_USER" \
    LANG="C.UTF-8" \
    LC_ALL="C.UTF-8" \
    PATH="/home/octoprint/octoprint-venv/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin" \
    "$@"
