@echo off
chcp 65001 >nul
java -Xmx4g -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "out;lib\jocl-2.0.4.jar" Main %*
