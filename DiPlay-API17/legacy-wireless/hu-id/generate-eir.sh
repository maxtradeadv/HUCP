#!/bin/bash
set -eu
cd "$(dirname "$0")"
kotlinc ../src/com/shilapi/xcertplay/usbbt/UsbBtIdentity.kt GenerateEir.kt -include-runtime -d /tmp/hucp-eir.jar
java -jar /tmp/hucp-eir.jar
