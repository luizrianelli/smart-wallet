@echo off
setlocal
title Atualizar Smart Wallet
cd /d "%~dp0"
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -ExecutionPolicy Bypass -File "%~dp0iniciar-interface.ps1" -Atualizar
set "wallet_exit=%errorlevel%"
echo.
echo Pressione uma tecla para fechar esta janela.
pause >nul
exit /b %wallet_exit%
