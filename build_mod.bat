@echo off
chcp 65001 >nul
title Build SMP Forge Hardcore v1.2.0 (Fabric 1.20.1)
echo ==========================================================
echo   BUILD MOD: SMP FORGE HARDCORE v1.2.0 - FABRIC 1.20.1
echo ==========================================================
where java >nul 2>nul
if errorlevel 1 (
  echo [LOI] Khong tim thay Java JDK 17! Hay cai JDK 17 ^(Adoptium Temurin 17^).
  pause
  exit /b 1
)
where gradle >nul 2>nul
if errorlevel 1 (
  echo [LOI] Khong tim thay Gradle!
  echo Hay dung GitHub Actions ^(co san .github\workflows\build.yml^) hoac mo bang IntelliJ IDEA.
  pause
  exit /b 1
)
call gradle build --no-daemon
if errorlevel 1 (
  echo.
  echo [LOI] Bien dich that bai! Kiem tra loader_version trong gradle.properties hoac ket noi mang.
  pause
  exit /b 1
)
echo.
echo [THANH CONG] File .jar nam trong thu muc: build\libs\
dir /b build\libs\*.jar
pause
