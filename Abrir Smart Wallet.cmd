@echo off
setlocal
title Smart Wallet
cd /d "%~dp0"
echo.
echo Smart Wallet - abrindo sua carteira...
echo.
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -ExecutionPolicy Bypass -File "%~dp0iniciar-interface.ps1"
set "wallet_exit=%errorlevel%"
echo.
if not "%wallet_exit%"=="0" echo O Smart Wallet nao conseguiu iniciar. Veja a mensagem acima.
echo Pressione uma tecla para fechar esta janela.
pause >nul
exit /b %wallet_exit%
