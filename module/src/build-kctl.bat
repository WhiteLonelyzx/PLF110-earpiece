@echo off
cd /d "%~dp0"
"C:\llvm\bin\clang.exe" --target=aarch64-linux-android -nostdlib -static -O2 -fno-stack-protector -fno-builtin -fuse-ld=lld -Wl,--build-id=none -Wl,-e,_start -o kctl.exe kctl.c
if errorlevel 1 exit /b 1
dir kctl.exe