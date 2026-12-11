@echo off
REM Instalador de UM CLIQUE do driver StormVR: de dois cliques aqui (ou arraste a pasta do SteamVR para cima deste arquivo).
REM Para liberar o firewall sozinho: botao direito > Executar como administrador.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0instalar.ps1" %*
echo.
pause
