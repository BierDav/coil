#!/usr/bin/env bash
# Downloads the packages of BierDav/dotktx.compose (skiko, Compose UI; release trial-4b9d5b8e0) and BierDav/ktor
# (release trial-4b9d5b8e0) to artifacts/feed, and
# libskiko for this machine to artifacts/native, from where the tests copy it. Needs gh.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p artifacts/feed artifacts/native
case "$(uname -s)-$(uname -m)" in
  Darwin-arm64) native=libskiko-osx-arm64.dylib local=libskiko.dylib ;;
  Linux-aarch64) native=libskiko-linux-arm64.so local=libskiko.so ;;
  *) native=libskiko-linux-x64.so local=libskiko.so ;;
esac
gh release download trial-4b9d5b8e0 -R BierDav/dotktx.compose -D artifacts/feed --clobber -p 'DotKtX.*.nupkg' &
gh release download ci-clr-native-desktop -R BierDav/skiko -p "$native" -O "artifacts/native/$local" --clobber &
gh release download trial-4b9d5b8e0 -R BierDav/ktor -D artifacts/feed --clobber -p 'DotKtX.*.nupkg' &
wait -n && wait -n && wait -n
ls artifacts/feed | grep Skiko; ls -l artifacts/native
