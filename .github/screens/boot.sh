#!/bin/bash
# Starts a virtual Android TV and waits for it.
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules >/dev/null
sudo udevadm control --reload-rules && sudo udevadm trigger --name-match=kvm; sleep 2
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p "$ANDROID_AVD_HOME"
B="$ANDROID_HOME/cmdline-tools/latest/bin"; I="system-images;android-34;android-tv;x86"
yes 2>/dev/null | "$B/sdkmanager" --install "$I" emulator platform-tools >/dev/null
echo no | "$B/avdmanager" create avd -n tv -k "$I" -d tv_1080p
[ -f ~/.android/adbkey ] || adb keygen ~/.android/adbkey; adb start-server
nohup "$ANDROID_HOME/emulator/emulator" -avd tv -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 3072 > emu.log 2>&1 &
for i in $(seq 50); do
  boot=$(timeout 5 adb shell getprop sys.boot_completed 2>&1 | tr -d '\r'); [ "$boot" = 1 ] && exit 0; sleep 5
done
echo "NO BOOT: $boot"; tail -40 emu.log; exit 1
